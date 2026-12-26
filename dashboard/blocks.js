// Shared by the region decoder and the live block overlay. Ores blend into rock.
export function material(name) {
  const b = name.toLowerCase()
  if (
    /^(air|cave_air|void_air|tall_grass|short_grass|fern|vine|glow_lichen|snow|ladder|rail|light)$/.test(
      b,
    )
  )
    return 0
  if (/torch|lantern/.test(b)) return 2
  if (/water|kelp|seagrass/.test(b)) return 3
  if (/lava/.test(b)) return 4
  if (/leaves/.test(b)) return 5
  if (/log|wood|stem/.test(b)) return 6
  if (/grass|moss/.test(b)) return 7
  if (/dirt|podzol|path/.test(b)) return 8
  if (/ice|snow/.test(b)) return 9
  if (/sand/.test(b)) return 10
  if (/planks|fence|door|stairs|chest|crafting_table/.test(b)) return 11
  if (/cobble|brick|furnace/.test(b)) return 12
  if (/gravel|clay/.test(b)) return 13
  return 1
}
export const size = 80,
  stride = 384,
  bottom = -64
export function index(x, y, z) {
  return (z * size + x) * stride + (y - bottom)
}

// The first 16 indices match the overview palette. Keep common variations
// in the same byte per voxel so eye level can select a more specific face.
export const blockFaces = [
  null,
  'stone',
  'torch',
  'water_still',
  'lava_still',
  'oak_leaves',
  'oak_log',
  'grass_block_top',
  'dirt',
  'snow',
  'sand',
  'oak_planks',
  'cobblestone',
  'gravel',
  'grass_block_side',
  'oak_log_top',
  'deepslate',
  'andesite',
  'diorite',
  'granite',
  'tuff',
  'calcite',
  'cobbled_deepslate',
  'mossy_cobblestone',
  'clay',
  'coarse_dirt',
  'rooted_dirt',
  'bedrock',
  'sandstone',
  'stone_bricks',
  'bricks',
  'obsidian',
  'basalt_side',
  'ice',
  'packed_ice',
  'moss_block',
  'birch_planks',
  'spruce_planks',
  'dark_oak_planks',
  'cherry_planks',
  'acacia_planks',
  'birch_log',
  'birch_log_top',
  'spruce_log',
  'spruce_log_top',
  'dark_oak_log',
  'dark_oak_log_top',
  'birch_leaves',
  'spruce_leaves',
  'cherry_leaves',
  'dark_oak_leaves',
  'crafting_table_side',
  'crafting_table_top',
  'furnace_side',
  'furnace_top',
  'deepslate_top',
  'sandstone_top',
  'basalt_top',
  'mud',
  'red_sand',
  'polished_andesite',
]
const variants = new Map(blockFaces.slice(16).map((name, i) => [name, i + 16]))
export function voxel(name) {
  const b = name.toLowerCase()
  if (b === 'basalt') return variants.get('basalt_side')
  if (b === 'crafting_table' || b === 'furnace')
    return variants.get(b + '_side')
  return variants.get(b) ?? material(b)
}
export const families = blockFaces.map((name, i) =>
  i < 16 ? i : material(name),
)
export function faceIndex(id, vertical, bottomFace) {
  if (id === 7) return vertical ? 14 : bottomFace ? 8 : 7
  const name = blockFaces[id]
  if (!vertical && name?.endsWith('_log')) return id === 6 ? 15 : id + 1
  if (!vertical && ['crafting_table_side', 'furnace_side'].includes(name))
    return bottomFace && name === 'crafting_table_side' ? 11 : id + 1
  if (!vertical && name === 'basalt_side') return variants.get('basalt_top')
  if (!vertical && ['deepslate', 'sandstone'].includes(name))
    return variants.get(name + '_top')
  return id
}
