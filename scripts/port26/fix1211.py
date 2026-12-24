# Mechanical renames from NeoForge 1.21.11 to NeoForge 1.21.1 (Mojang names), applied after a port from main.
# Idempotent. The rest is done by hand on the branch. usage: fix1211.py [source root]
import re, glob, sys
root = sys.argv[1] if len(sys.argv) > 1 else "src/main/java"
RULES = [
    (r"net\.minecraft\.resources\.Identifier\b", "net.minecraft.resources.ResourceLocation"),
    (r"\bIdentifier\b", "ResourceLocation"),
    (r"\.identifier\(\)", ".location()"),
    (r"\bEntitySpawnReason\b", "MobSpawnType"),
    (r"\.snapTo\(", ".moveTo("),
    (r"Blocks\.IRON_CHAIN\b", "Blocks.CHAIN"),
    (r'"minecraft:iron_chain', '"minecraft:chain'),
    (r"Blocks\.PALE_OAK_(PLANKS|LOG|DOOR)\b", r"Blocks.BIRCH_\1"),
    (r"Blocks\.PALE_MOSS_BLOCK\b", "Blocks.MOSS_BLOCK"),
    (r"AddServerReloadListenersEvent", "AddReloadListenerEvent"),
    (r"\.create\(([\w.()]+), (?:MobSpawnType\.\w+|reason)\)", r".create(\1)"),
    (r"\.getString\(((?:Powers\.)?GENUS_KEY)\)\.isPresent\(\)", r".contains(\1)"),
    (r'(\w+)\.getString\(("\w+")\)\.orElse\(null\)', r"(\1.contains(\2) ? \1.getString(\2) : null)"),
    (r"new net\.minecraft\.network\.chat\.HoverEvent\.ShowText\(", "new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, "),
    (r"new net\.minecraft\.network\.chat\.ClickEvent\.RunCommand\(", "new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, "),
    (r"Blocks\.(?:SPRUCE|DARK_OAK|OAK)_SHELF\b", "Blocks.CHISELED_BOOKSHELF"),
    (r"\(the 1\.21\.9 shelf\)", "(1.21.1 has no shelf block, so the chiseled bookshelf)"),
    (r"ChiseledBookShelfBlock\.FACING", "HorizontalDirectionalBlock.FACING"),
    (r"new DustParticleOptions\((0x[0-9A-F]{6}), ", r"new DustParticleOptions(net.minecraft.world.phys.Vec3.fromRGB24(\1).toVector3f(), "),
    (r"\.hurtServer\([\w.()]+, ", ".hurt("),
    (r"\.getBooleanOr\(([^,]+), false\)", r".getBoolean(\1)"),
    (r"\.getIntOr\(([^,]+), 0\)", r".getInt(\1)"),
    (r"\.getLongOr\(([^,]+), 0L?\)", r".getLong(\1)"),
    (r"\.getStringOr\(([^,]+), \"\"\)", r".getString(\1)"),
    (r"(\w+)\.getIntOr\((\"[^\"]+\"), ([^)]+)\)", r"(\1.contains(\2) ? \1.getInt(\2) : \3)"),
    (r"(\w+)\.getStringOr\((\"[^\"]+\"), ([^)]+)\)", r"(\1.contains(\2) ? \1.getString(\2) : \3)"),
    (r"\.getCompoundOrEmpty\(", ".getCompound("),
    (r"\.spawnAtLocation\(\w+, ", ".spawnAtLocation("),
    (r"\.getMinY\(\)", ".getMinBuildHeight()"),
    (r"MobEffects\.SLOWNESS\b", "MobEffects.MOVEMENT_SLOWDOWN"),
    (r"MobEffects\.STRENGTH\b", "MobEffects.DAMAGE_BOOST"),
    (r"MobEffects\.SPEED\b", "MobEffects.MOVEMENT_SPEED"),
    (r"MobEffects\.RESISTANCE\b", "MobEffects.DAMAGE_RESISTANCE"),
    (r"MobEffects\.HASTE\b", "MobEffects.DIG_SPEED"),
    (r"MobEffects\.JUMP_BOOST\b", "MobEffects.JUMP"),
    (r"MobEffects\.NAUSEA\b", "MobEffects.CONFUSION"),
    (r"MobEffects\.MINING_FATIGUE\b", "MobEffects.DIG_SLOWDOWN"),
    (r"MobEffects\.INSTANT_HEALTH\b", "MobEffects.HEAL"),
    (r"MobEffects\.INSTANT_DAMAGE\b", "MobEffects.HARM"),
    (r"world\.entity\.projectile\.arrow\.", "world.entity.projectile."),
    (r"world\.entity\.npc\.(?:wanderingtrader|villager)\.", "world.entity.npc."),
    (r"\.teleportTo\(([^;]*?),\s*(?:java\.util\.)?Set\.of\(\),\s*([^;]*?),\s*false\)", r".teleportTo(\1, \2)"),
    (r"\.lookupOrThrow\((\w+\.)?(Registries\.\w+)\)\.getValue\(", r".registryOrThrow(\1\2).get("),
    (r"\.lookupOrThrow\((\w+\.)?(Registries\.\w+)\)\s*\n(\s*)\.getValue\(", r".registryOrThrow(\1\2)\n\3.get("),
    (r"Commands\.hasPermission\(Commands\.LEVEL_GAMEMASTERS\)\.test\((\w+)\)", r"\1.hasPermission(2)"),
    (r"\.sendParticles\((\w+), (\w+), (false|true), (?:false|true), ", r".sendParticles(\1, \2, \3, "),
    (r"BlockStateParser\.parseForBlock\(BuiltInRegistries\.BLOCK,", "BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(),"),
]
n = 0
for p in glob.glob(root + "/**/*.java", recursive=True):
    s = o = open(p, encoding="utf-8").read()
    for a, b in RULES:
        s = re.sub(a, b, s)
    if s != o:
        open(p, "w", encoding="utf-8").write(s); n += 1
print("fix1211: changed", n, "files")
