// Local box models. Y is up, actors face +Z before applying Minecraft yaw.
export function parts(actor) {
  const boxes = []
  const box = (x, y, z, w, h, d, color, hinge = 0) =>
    boxes.push({ x, y, z, w, h, d, color, hinge })
  const t = actor.type,
    player = t === 'PLAYER',
    willow = actor.label === 'Willow'
  const black = 0x251f24,
    white = 0xf5edce
  function eyes(y, z, r = 0.14, c = black) {
    for (let s of [-1, 1]) box(s * r, y, z, 0.073, 0.077, 0.03, c)
  }
  function legs(w, d, h, width, color) {
    for (let x of [-1, 1])
      for (let z of [-1, 1])
        box(x * w, h / 2, d * z, width, h, width, color, x * z)
  }
  if (/SPIDER|SILVERFISH|ENDERMITE/.test(t)) {
    box(0, 0.42, -0.25, 0.69, 0.56, 0.83, 0x4b4048)
    box(0, 0.39, 0.31, 0.55, 0.51, 0.55, black)
    for (let s of [-1, 1])
      for (let i = 0; i < 4; i++)
        box(
          s * 0.53,
          0.25,
          i * 0.23 - 0.38,
          0.54,
          0.12,
          0.1,
          0x473946,
          (i % 2 ? 1 : -1) * s,
        )
    eyes(0.43, 0.61, 0.14, 0xff3524)
  } else if (/SLIME|MAGMA_CUBE/.test(t)) {
    box(0, 0.52, 0, 1, 1, 1, t === 'SLIME' ? 0x85cc59 : 0x892b24)
    eyes(0.61, 0.51, 0.23)
  } else if (/BAT|BEE|ALLAY|VEX|PHANTOM|PARROT/.test(t)) {
    box(0, 0.25, 0, 0.34, 0.37, 0.53, t === 'BEE' ? 0xffaf38 : 0x674d4c)
    for (let s of [-1, 1])
      box(
        s * 0.34,
        0.35,
        0,
        0.39,
        0.07,
        0.27,
        t === 'BAT' ? 0x544556 : 0xd0ece6,
        3,
      )
    eyes(0.29, 0.27, 0.1)
  } else if (/COD|SALMON|SQUID|FISH|DOLPHIN/.test(t)) {
    box(0, 0.27, 0, 0.35, 0.38, 0.86, t.includes('SQUID') ? 0x424462 : 0xdb8974)
    box(0, 0.27, -0.48, 0.06, 0.54, 0.19, 0x6699ab, 1)
    eyes(0.33, 0.43, 0.12)
  } else if (/WOLF|CAT|FOX/.test(t)) {
    const fur = t === 'FOX' ? 0xc6622d : t === 'CAT' ? 0xaf8354 : 0xb7b3ac
    legs(0.16, 0.29, 0.33, 0.125, fur)
    box(0, 0.51, 0, 0.47, 0.43, 0.93, fur)
    box(0, 0.75, 0.48, 0.45, 0.43, 0.45, fur)
    box(0, 0.69, 0.76, 0.26, 0.16, 0.2, white)
    box(0, 0.75, 0.86, 0.13, 0.08, 0.07, black)
    for (let s of [-1, 1]) box(s * 0.14, 1, 0.48, 0.13, 0.18, 0.12, fur)
    eyes(0.8, 0.72, 0.12)
    box(0, 0.58, -0.62, 0.12, 0.12, 0.5, fur)
  } else if (t === 'CHICKEN') {
    box(0, 0.37, 0, 0.39, 0.37, 0.55, white)
    box(0, 0.64, 0.2, 0.3, 0.33, 0.3, white)
    box(0, 0.61, 0.41, 0.23, 0.11, 0.15, 0xe8a241)
    box(0, 0.5, 0.34, 0.13, 0.14, 0.08, 0xb83922)
    for (let s of [-1, 1])
      box(s * 0.11, 0.11, 0, 0.055, 0.22, 0.07, 0xef9b29, s)
    eyes(0.71, 0.36, 0.1)
  } else if (t === 'CREEPER') {
    legs(0.16, 0.23, 0.38, 0.26, 0x548745)
    box(0, 0.86, 0, 0.51, 1.06, 0.46, 0x73b758)
    box(0, 1.48, 0, 0.66, 0.64, 0.66, 0x99cc66)
    eyes(1.54, 0.34, 0.14)
    box(0, 1.36, 0.34, 0.23, 0.12, 0.03, 0x294237)
  } else if (
    player ||
    actor.kind === 'villager' ||
    /ZOMBIE|SKELETON|FROSTBITE|DROWNED|HUSK|PILLAGER|VINDICATOR|ENDERMAN|WITCH|STRAY|BOGGED|PIGLIN|GOLEM|GUARDIAN|EVOKER|BLAZE|WARDEN/.test(
      t,
    )
  ) {
    const tall = t === 'ENDERMAN',
      villager = actor.kind === 'villager',
      bone = /SKELETON|STRAY|BOGGED|FROSTBITE/.test(t)
    const skin = player
      ? willow
        ? 0xffc48a
        : 0xe8aa78
      : tall
        ? 0x282335
        : villager
          ? 0xb88367
          : bone
            ? 0xdddaca
            : 0x7aaa65
    const shirt = player
      ? willow
        ? 0x789f45
        : actor.label === 'Alder'
          ? 0x32877d
          : 0x558bcc
      : villager
        ? 0x875340
        : bone || tall
          ? skin
          : 0x477981
    const hair = willow ? 0xb54d28 : 0x603928
    const base = tall ? 1.25 : 0.69
    for (let s of [-1, 1]) {
      box(
        s * 0.148,
        base / 2,
        0,
        bone ? 0.14 : 0.255,
        base,
        0.26,
        tall ? skin : bone ? white : 0x404459,
        s,
      )
      box(
        s * 0.385,
        base + 0.35,
        0,
        bone ? 0.14 : 0.206,
        0.68,
        0.25,
        player ? shirt : skin,
        -2 * s,
      )
      if (player) box(s * 0.385, base + 0.06, 0, 0.21, 0.18, 0.26, skin, -2 * s)
    }
    box(0, base + 0.34, 0, 0.57, 0.71, 0.34, shirt)
    const y = base + 1
    box(0, y, 0, 0.58, 0.59, 0.56, skin)
    eyes(y, 0.29, 0.14, tall ? 0xc695ed : black)
    if (villager) box(0, y - 0.095, 0.36, 0.13, 0.25, 0.2, 0x925c46)
    if (player) {
      box(0, y + 0.23, 0, 0.63, 0.18, 0.62, hair)
      box(0, y - 0.02, -0.24, 0.62, 0.55, 0.15, hair)
      for (let s of [-1, 1])
        box(s * 0.27, y + 0.01, 0, 0.08, willow ? 0.68 : 0.31, 0.57, hair)
      if (!willow) box(0, y - 0.22, 0.27, 0.42, 0.13, 0.05, hair)
      box(0, base + 0.15, 0.18, 0.58, 0.1, 0.04, 0xbe874e)
      if (actor.held && actor.held !== 'AIR') {
        const tool = /AXE|SWORD|HOE|SHOVEL/.test(actor.held)
        box(
          -0.4,
          base + 0.11,
          0.35,
          tool ? 0.065 : 0.25,
          tool ? 0.08 : 0.25,
          tool ? 0.69 : 0.25,
          0x92603e,
          2,
        )
        if (tool)
          box(
            -0.4,
            base + 0.13,
            0.7,
            0.105,
            actor.held.includes('AXE') ? 0.53 : 0.15,
            0.14,
            0xbaced5,
            2,
          )
      }
    }
  } else {
    const pig = t === 'PIG',
      cow = t.includes('COW'),
      wool = t === 'SHEEP',
      long = /HORSE|DONKEY|LLAMA|CAMEL/.test(t)
    const fur = pig
      ? 0xf09b91
      : wool
        ? 0xf4eedf
        : cow
          ? 0x714c3c
          : /FOX|CAT/.test(t)
            ? 0xcd7738
            : long
              ? 0xa46b44
              : 0x95887a
    const h = long ? 0.83 : pig ? 0.34 : 0.5
    legs(0.26, 0.42, h, 0.18, wool ? 0xb99a77 : fur)
    box(0, h + 0.34, 0, 0.84, 0.71, 1.22, fur)
    const y = h + (long ? 1.02 : wool ? 0.55 : 0.48)
    if (long) box(0, h + 0.72, 0.5, 0.43, 0.78, 0.43, fur)
    box(0, y, 0.61, 0.57, 0.55, 0.56, wool ? 0x968278 : fur)
    box(0, y - 0.1, 0.93, 0.33, 0.19, 0.14, pig ? 0xce6e72 : 0xbaa293)
    eyes(y + 0.05, 0.9, 0.18)
    for (let s of [-1, 1]) {
      if (cow) box(s * 0.42, h + 0.39, -0.16, 0.035, 0.31, 0.52, white)
      box(s * 0.26, y + 0.26, 0.58, 0.11, 0.18, 0.13, cow ? white : fur)
    }
  }
  return boxes
}
