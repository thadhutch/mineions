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
