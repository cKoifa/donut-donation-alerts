# Donut Donation Alerts (Fabric, Minecraft 26.3)

Stream-style donation alerts for DonutSMP. When someone `/pay`s you, a toast slides into the
top-right corner with their head, name and the amount. Every tier has its own sound, and the
effects get bigger the more they send. Anything at or above **$5B** plays the final (GODLIKE) animation.

Client-side only. It just reads your chat, so the server needs nothing installed.

## Install
1. Install **Fabric Loader 0.20.1+** for **Minecraft 26.3**.
2. Put **Fabric API** (0.169.0+26.3 or newer) and `donut-donation-alerts-1.0.0.jar` in `.minecraft/mods`.
3. Launch the game, then run `/donationalert testall` to see every tier.

## Tiers
| Amount | Tier | Sound | Adds |
|---|---|---|---|
| $0+ | Tip | XP orb | Toast with head + name + amount |
| $1K+ | Nice! | Two-note pling | Colored border |
| $10K+ | Sweet! | Amethyst chime + arpeggio | Head frame, twinkling sparkles |
| $100K+ | Big Donation! | Level-up + chimes | Shine sweep, particles around you |
| $1M+ | HUGE Donation! | Bell arpeggio + twinkle | Pulsing glow |
| $10M+ | MASSIVE Donation! | Challenge complete + firework | Gold toast, spinning rays, confetti burst, totem particles |
| $100M+ | MEGA DONATION | Totem + fireworks | **Full-screen animation**: flash, god rays, big bouncing head, amount counts up, confetti rain, totem pop |
| $500M+ | LEGENDARY DONATION | + Dragon growl | Counter-rotating rays, screen shake, shockwave, fireworks |
| $1B+ | MYTHIC DONATION | + Beacon + raid horn | Rainbow everything, repeating shockwaves, lightning flashes |
| $5B+ | GODLIKE DONATION | + Dragon death + end portal | Warp-speed starfield, rainbow tint, nonstop fireworks (final tier) |

## Commands
- `/donationalert test <amount> [player]`: preview, e.g. `test 100M` or `test 5B Notch`
- `/donationalert testall`: one donation for every tier
- `/donationalert simulate <chat line>`: check whether a real chat line is detected
- `/donationalert toggle`, `volume <0-100>`, `tiers`, `clear`, `reload`

## Config: `.minecraft/config/donutdonations.json`
`enabled`, `volume`, `cinematics`, `worldParticles`, `totemAnimation`, `minimumAmount`, `maxToasts`,
`toastDurationMultiplier`, `offsetX`/`offsetY` (move the toasts if your potion icons overlap), and `patterns`.

**Detection:** it matches server messages like `Steve paid you $2.5M.` (also `$1,500`, `$250.50`, K/M/B/T,
DonutSMP small-caps text, Bedrock `.names`). Your own outgoing `You paid Steve ...` never triggers it.
Patterns are anchored to the start of the line, so a player typing "X paid you $1B" in public chat
can't fake an alert. If DonutSMP ever changes its wording, copy the real line into
`/donationalert simulate ...` to test it, then edit `patterns` (named groups: `name`, `amount`, optional `suffix`)
and run `/donationalert reload`.

## Build
`gradlew build` (JDK 25+). The jar ends up in `build/libs/`.
