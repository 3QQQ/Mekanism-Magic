"""Read-only preflight for the exact Mekanism Magic 2.x NeoForge JAR. Requires Python 3.11+."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import sys
import tomllib
from zipfile import BadZipFile, ZipFile

ROOT = Path(__file__).resolve().parents[1]
MOD = "mekanism_magic"
LOADER = "neoforge"
GAME = "1.21.1"
DATA = f"data/{MOD}/"
CODE = "com/example/mekanismmagic/integration/"
BRIDGES = ("malum", "goety", "astralsorcery", "forbidden_arcanus")
FEATURES = ("ars_nouveau_machine_content", "mekanism_extras_integration", "mekenergistics_integration",
            "ae2_integration", "natures_aura_integration", "forbidden_arcanus_integration")
REQUIRED_CLASSES = (
    "IntegrationAbiVerifier", "malum/MalumContentModule", "goety/GoetyContentModule",
    "astralsorcery/AstralSorceryContentModule", "universal/UniversalRecipeCatalog",
    "universal/UniversalMagicMachineBlockEntity", "universal/UniversalMagicAssemblyBlockEntity",
    "universal/UniversalMagicRitualBlockEntity", "universal/UniversalMagicCollectorBlockEntity",
    "universal/UniversalMagicResourceBlockEntity", "universal/UniversalMagicMatrixBlockEntity",
    "universal/UniversalFactoryBlockEntity", "universal/client/jei/UniversalMagicJeiPlugin",
    "ae2/Ae2UniversalJeiTransfer", "ae2/Ae2UniversalPatternRequest", "ae2/Ae2InstalledMediaPreview",
    "ae2/mohist/MohistCoreBlockEntity", "ae2/mohist/MohistCrafting", "ae2/mohist/MohistStructure",
    "jade/MekanismMagicJadePlugin", "mekenergistics/MekEnergisticsUpgradeEligibility",
)
MACHINES = {"universal_magic_machine", "universal_magic_assembly", "universal_magic_ritual",
            "universal_magic_resource", "universal_magic_collector", "mohist_core"}
FACTORIES = {f"{tier}_universal_{kind}_factory"
             for tier in ("basic", "advanced", "elite", "ultimate", "absolute", "supreme", "cosmic", "infinite")
             for kind in ("conversion", "assembly")}
PARTS = {"mohist_axis", "mohist_arc", "mohist_base", "mohist_pattern_vault"}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def source_version():
    properties = (ROOT / "gradle.properties").read_text(encoding="utf-8")
    versions = re.findall(r"^mod_version=(\S+)$", properties, re.MULTILINE)
    require(len(versions) == 1, "Expected one mod_version in gradle.properties")
    return versions[0]


def verify_notes(notes):
    markers = list(re.finditer(r"^## (English|中文)[ \t]*$", notes, re.MULTILINE))
    require([m[1] for m in markers] == ["English", "中文"], "Expected one English section before one Chinese section")
    require(notes[markers[0].end():markers[1].start()].strip() and notes[markers[1].end():].strip(),
            "Both changelog sections must have content")


def verify_tag(version, tag):
    require(version == "2.0" or re.fullmatch(r"2\.\d+\.\d+(?:\.\d+)?", version),
            f"Unexpected source version {version}")
    if tag is not None:
        require(version == "2.0" or re.fullmatch(r"2\.\d+\.\d+", version),
                f"Development revision cannot be published: {version}")
        require(tag == f"v{version}-{LOADER}-{GAME}", f"Tag {tag} does not match version {version}")


def check_machines(archive, names, entries):
    machines = {row["id"] for row in entries if row["profile"] == "machine"}
    active = MACHINES | FACTORIES
    require(active <= machines, f"Missing active contracts: {sorted(active - machines)}")
    legacy = machines - active
    require("universal_magic_matrix" in legacy and len(legacy) == 80, "Review the 2.0 migration ledger")
    recipe_root = DATA + "recipe/"
    outputs = {}
    for name in names:
        if not name.startswith(recipe_root) or not name.endswith(".json"):
            continue
        record = json.loads(archive.read(name))
        result = record.get("result")
        if isinstance(result, dict):
            result = result.get("id")
        if isinstance(result, str) and result.startswith(MOD + ":"):
            outputs[name] = result.split(":", 1)[1]
    retired_recipes = sorted(name for name, item in outputs.items() if item in legacy)
    require(not retired_recipes, f"Retired crafting outputs: {retired_recipes[:4]}")
    for item in sorted(active | PARTS):
        require(outputs.get(f"{recipe_root}{item}.json") == item, f"Missing or wrong crafting output: {item}")
    for item in sorted(legacy):
        require(f"{DATA}loot_table/blocks/{item}.json" in names, f"Missing legacy drop: {item}")
    for lang in ("en_us", "zh_cn"):
        labels = json.loads(archive.read(f"assets/{MOD}/lang/{lang}.json"))
        for item in sorted(machines):
            title = labels.get(f"block.{MOD}.{item}")
            require(title and title == labels.get(f"container.{MOD}.{item}"), f"Mismatched {lang} title: {item}")
    return len(active | PARTS), len(legacy)


def verify_jar(path, version, entries):
    require(path.name == f"{MOD}-{version}-{LOADER}-{GAME}.jar", "Unexpected archive filename")
    with ZipFile(path) as archive:
        names = set(archive.namelist())
        require(len(names) == len(archive.namelist()) and archive.testzip() is None, "Duplicate or corrupt ZIP entry")
        metadata = tomllib.loads(archive.read("META-INF/neoforge.mods.toml").decode("utf-8"))
        mods = metadata["mods"]
        require(len(mods) == 1 and mods[0]["modId"] == MOD and mods[0]["version"] == version,
                "The embedded mod ID or version differs from the release")
        dependencies = {row["modId"]: row for row in metadata["dependencies"][MOD]}
        for dep in ("minecraft", LOADER, "mekanism"):
            require(dependencies[dep]["type"] == "required", f"Missing required dependency: {dep}")
        require(dependencies["minecraft"]["versionRange"] == f"[{GAME}]", "Unexpected Minecraft version")
        for dep in BRIDGES:
            require(dependencies[dep]["type"] == "optional", f"Expected optional integration: {dep}")
        flags = archive.read("META-INF/mekanism_magic_features.properties").decode("utf-8").splitlines()
        for flag in FEATURES:
            require(f"{flag}=true" in flags, f"Disabled integration: {flag}")
        abi = json.loads(archive.read("META-INF/mekanism_magic/compatibility-abi.json"))
        require(abi["schemaVersion"] == 1, "Unexpected compatibility ABI schema")
        missing_apis = set(BRIDGES) - abi["integrations"].keys()
        require(not missing_apis, f"Missing compatibility metadata: {sorted(missing_apis)}")
        for bridge in BRIDGES:
            api = abi["integrations"][bridge]
            require(api["compiledAgainst"].get(bridge) and api["classes"] and api["methods"],
                    f"Empty compatibility metadata for {bridge}")
        leaked = sorted(name for name in names if name.endswith((".jar", "SelfTest.class", "GameTests.class"))
                        or "/uitest/" in name or name.startswith(DATA + "recipe/stage23_"))
        require(not leaked, f"Development content or nested binary in release: {leaked[:4]}")
        active, retired = check_machines(archive, names, entries)
        missing = [cls for cls in REQUIRED_CLASSES if CODE + cls + ".class" not in names]
        require(not missing, f"Missing runtime classes: {missing}")
    return active, retired


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", type=Path, help="Built or downloaded archive, default is the current Gradle archive")
    parser.add_argument("--notes", type=Path, default=ROOT / "docs/RELEASE_NOTES_2.0_CF_DRAFT.md")
    parser.add_argument("--tag", help="Enforce a published tag. Omit only for local development checks.")
    args = parser.parse_args()
    try:
        version = source_version()
        verify_tag(version, args.tag)
        verify_notes(args.notes.read_text(encoding="utf-8-sig"))
        path = args.jar or ROOT / f"build/libs/{MOD}-{version}-{LOADER}-{GAME}.jar"
        contracts = json.loads((ROOT / "config/machine-contracts.json").read_bytes())
        active, retired = verify_jar(path, version, contracts["entries"])
        mode = args.tag or "local check without a release tag"
        print(f"Verified {path.name} ({mode}), {active} active recipes, {retired} legacy devices")
        print(f"SHA-256 {hashlib.sha256(path.read_bytes()).hexdigest()}")
        return 0
    except (OSError, KeyError, ValueError, TypeError, BadZipFile) as failure:
        print(f"Release check failed: {failure}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
