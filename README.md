# PvPKits (Paper 1.21.11)

Nine PvP abilities based on the main PvP gamemodes. Each one is an **item**: keep it anywhere in
your inventory to get its passive, two abilities and ultimate.

**Every player gets a random ability the first time they join** (players who were on the server
before the plugin was installed get one on their next join).

## Building

You need **Java 21** and either Gradle or Maven.

```
gradle build        # jar ends up in build/libs/PvPKits-1.0.0.jar
# or
mvn package         # jar ends up in target/PvPKits-1.0.0.jar
```

You can also open the folder in IntelliJ IDEA (it picks up `build.gradle.kts`) and run the `build` task.
Drop the jar into your server's `plugins/` folder and restart.

## Controls

| Key | Does |
|---|---|
| Sneak + F | Ability 1 |
| Sneak + Q (or Sneak + F looking down) | Ability 2 |
| Sneak + F looking straight up | Ultimate |
| `/ability 1`, `/ability 2`, `/ability ult` | Same thing, for keybind mods |

F and Q work normally when you're not sneaking. Abilities and the ultimate can't be used at the
same time. The action bar shows cooldowns and your ultimate progress.

## Commands

| Command | |
|---|---|
| `/kit` | Open the ability menu (admins only by default) |
| `/kit <ability> [player]` | Give an ability item (admins only by default) |
| `/kit list` · `/kit info <ability>` · `/kit clear` | List, describe, or remove your ability |
| `/kit reload` | Reload `config.yml` (admin) |

Ability ids: `sword`, `axe`, `spear_mace`, `uhc`, `neth_pot`, `smp`, `diamond_smp`, `crystal`, `cart`.

## Abilities

| Ability | Passive | Ability 1 | Ability 2 | Ultimate (how to unlock) |
|---|---|---|---|---|
| **Sword** | Permanent Strength I | **Bleed**: next hit bleeds ½ heart / 2s for 10s (20s cd) | **Parry**: block everything for 2s (10s cd) | **Sword Storm**: swords rain within 5 blocks, 1 heart/s, 20s (5 hit combo) |
| **Axe** | Shield stuns last 8s | **Dismantle**: thrown axe, normal hit + 5s shield stun (15s cd) | **Cleave**: enemy axe hits blocked, +35% damage, 15s (20s cd) | **Axe Storm**: 2 orbiting axes, auto-stun shields, 15s (10 axe crits) |
| **Spear Mace** | Lunges cost half hunger, -30% fall damage | **Feather Falling**: no fall damage 10s (30s cd) | **Lunge**: lunges 10% farther for 10s (15s cd) | **Slam**: +25% dmg, +15% range, launch grounded players 10 blocks, 10s (3 mace hits in a row) |
| **UHC** | Your fire/lava ignore Fire Resistance, your lava +15% | **Protection**: -15% damage 15s (30s cd) | **Anti-Stun**: 50% chance axes don't stun your shield, 10s (20s cd) | **Golden Head**: golden apples give god-apple absorption, 20s (hit 15 times by players) |
| **Netherite Pot** | Instant Health II heals 15% more | **Combo**: +15% range 15s (25s cd) | **Protection**: +20% armor 15s (30s cd) | **Master-Of-the-Blade**: +15% range, +20% crit damage, +15% armor, 15s (5 hit combo) |
| **SMP** | Good potion effects last 20% longer | **Knockback**: +1 knockback 10s (20s cd) | **Block Master**: shield can't be disabled 10s (25s cd) | **Resistance**: Resistance III + 30% less damage, 25s (10 crits on players) |
| **Diamond SMP** | 50% faster in cobwebs | **Auto-Stun**: swords stun shields, stuns +15% longer, 10s (25s cd) | **Gladiator**: +20% damage, 20% faster attacks, 20s (20s cd) | **Warrior**: +25% dmg, half attack cooldown, Haste II, Mending +15%, 20s (5 hit combo on players) |
| **Vanilla/Crystal** | -25% crystal & anchor damage | **Quick-Crystal**: placed crystals auto-explode, +10% dmg, 15s (20s cd) | **Mechanical-Genius**: anchors auto-explode, 10s (30s cd) | **Mechanical-Monster**: no Slow Falling, immune to crystals/anchors, 20s (pop 3 totems) |
| **Cart** | -50% TNT minecart damage | **No Flint n Steel Needed!**: crossbow arrows detonate TNT carts, 15s (20s cd) | **Auto-Aim**: arrows home onto your TNT carts within 3 blocks, 10s (25s cd) | **EXPLOSION**: 10-block blast that can't hurt you (hit players with TNT carts 5 times) |

A "combo" means hits no more than 2s apart; getting hit breaks it.

## Other mechanics

- **Off-ability weapons** deal 25% less damage (e.g. an axe while you have the Sword ability).
  Allowed weapons per ability are in `config.yml` under `kits.<id>.weapons`.
- **Power Shards** drop when a player is killed by another player, and can be crafted:

  ```
  Ender Pearl | Gold Block    | Ender Pearl
  Gold Block  | Diamond Block | Gold Block
  Ender Pearl | Gold Block    | Ender Pearl
  ```

  Right-click one: +20% ability damage, stacks to 5, lost on death.
- Your ability item stays with you when you die.

## config.yml

Generated on first start. Everything listed below can be changed there, then `/kit reload`:
ability cooldowns, allowed weapons, the off-weapon debuff, Power Shard settings, whether everyone can
use `/kit` (`menu-for-everyone`, off by default so abilities stay random), random abilities on first join,
whether Power Shards are craftable, and the look angle for the Sneak+F controls.

Other numbers (durations, percentages) are constants at the top of each file in
`src/main/java/dev/pvpkits/kits/`.

## Resource pack (custom textures)

`PvPKits-ResourcePack.zip` turns the **Power Shard** into a 3D glass jar with a soul floating inside its glowing core.
(Sword Storm and Axe Storm use normal diamond swords and diamond axes.)

Players **without** the pack still see the normal vanilla items, so nothing looks broken.

**Make the server send it automatically:**

1. Upload `PvPKits-ResourcePack.zip` somewhere with a direct download link
   (e.g. [mc-packs.net](https://mc-packs.net), or a GitHub release).
2. In `server.properties` set:
   ```
   resource-pack=<direct download link>
   resource-pack-sha1=<sha1 of the zip>
   require-resource-pack=false
   ```
   mc-packs.net shows the SHA-1 after you upload. Set `require-resource-pack=true` to force it.
3. Restart the server.

The pack's source is in `resourcepack/`. The textures are generated by `shard3d.py`,
or you can edit the PNGs directly. Re-zip the *contents* of the folder (so `pack.mcmeta` is at the top).
