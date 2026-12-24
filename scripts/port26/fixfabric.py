# Mechanical renames from a NeoForge (or Forge 1.20.1) line to its Fabric line, applied after a port.
# The Fabric branches carry small event classes in com.sablednah.crawlspace.fabric.event, named and shaped like
# the loader's own, so a handler's body is the same on every loader and only these names change. Idempotent.
# What it cannot do: CrawlSpace.java and CrawlWorldgen.java (registration) are the Fabric branch's own files. A new
# listener there is added by hand; this script ends by naming any the Fabric entry point does not have.
# usage: fixfabric.py [source root] [the NeoForge line's CrawlSpace.java, to check the listeners against]
import glob, os, re, sys
root = sys.argv[1] if len(sys.argv) > 1 else "src/main/java"
EV = "com.sablednah.crawlspace.fabric.event."
RULES = [
    # 1.20.1: two events that are inner classes on Forge and top-level on NeoForge.
    (r"net\.minecraftforge\.event\.entity\.living\.MobSpawnEvent\.FinalizeSpawn\b", EV + "FinalizeSpawnEvent"),
    (r"net\.minecraftforge\.eventbus\.api\.Event\.Result\.", EV + "Result."),
    (r"net\.minecraftforge\.event\.ForgeEventFactory\.onFinalizeSpawn", EV + "EventHooks.finalizeMobSpawn"),
    # 1.20.1: a player's tick is one event with a phase; here it is NeoForge's, fired only at the end.
    (r"net\.minecraftforge\.event\.TickEvent;", EV + "PlayerTickEvent;"),
    (r"TickEvent\.PlayerTickEvent e\)", "PlayerTickEvent.Post e)"),
    (r"e\.phase != TickEvent\.Phase\.END \|\| !\(e\.player ", "!(e.getEntity() "),
    (r"net\.(?:neoforged\.neoforge|minecraftforge)\.event\.(?:[a-z]+\.)*([A-Z]\w+)", EV + r"\1"),
    (r"net\.(?:neoforged\.neoforge|minecraftforge)\.common\.util\.FakePlayer", "net.fabricmc.fabric.api.entity.FakePlayer"),
    (r"net\.(?:neoforged|minecraftforge)\.fml\.ModList\.get\(\)\.isLoaded\(",
     "net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("),
    # 1.20.1: two methods Forge patches in. Reach is an attribute there, 4.5 before anything changes it.
    (r"\bplayer\.getBlockReach\(\)", "(player.isCreative() ? 5.0 : 4.5)"),
    # NeoForge 26.x has the break event as a class of its own.
    (r"\bBreakBlockEvent\b(?! extends)", "BlockEvent.BreakEvent"),
    # NeoForge adds a SavedDataType constructor without vanilla's data fixer; Fabric API lets that be null.
    (r"(new SavedDataType<>\([^;]*?CODEC)\);", r"\1, null);"),
    (r"\b(\w+)\.getPersistentData\(\)", r"com.sablednah.crawlspace.fabric.Persist.of(\1)"),
]
# Only where the constructor is public: 1.21.1 has the class and not that. A legacy pack format says 1.20.1.
if os.path.exists(os.path.join(root, "../resources/pack.mcmeta")):
    RULES.append((r"\b((?:net\.minecraft\.resources\.)?ResourceLocation)\.parse\(", r"new \1("))
OWN = ("/crawlspace/fabric/", "/crawlspace/mixin/")
n = 0
for p in glob.glob(root + "/**/*.java", recursive=True):
    if any(o in p for o in OWN):
        continue
    s = o = open(p, encoding="utf-8").read()
    for a, b in RULES:
        s = re.sub(a, b, s)
    if s != o:
        open(p, "w", encoding="utf-8").write(s); n += 1
print("fixfabric: changed", n, "files")
left = [p for p in glob.glob(root + "/**/*.java", recursive=True) if not any(o in p for o in OWN)
        and re.search(r"net\.neoforged\.neoforge\.(?!common\.ModConfigSpec)|net\.minecraftforge\.(?!common\.ForgeConfigSpec|fml\.config)",
                      open(p, encoding="utf-8").read())]
for p in left:
    print("fixfabric: loader names left in", p)
if len(sys.argv) > 2:
    want = set(re.findall(r"([A-Z]\w+::on\w+)", open(sys.argv[2], encoding="utf-8").read()))
    have = set(re.findall(r"([A-Z]\w+::on\w+)", open(root + "/com/sablednah/crawlspace/CrawlSpace.java", encoding="utf-8").read()))
    for m in sorted(want - have):
        print("fixfabric: LISTENER MISSING on Fabric:", m)
    sys.exit(1 if want - have or left else 0)
