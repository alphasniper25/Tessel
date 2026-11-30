# Build 58 native gallery

The images use Android Compose and the live Android game renderer under Robolectric native graphics. The baseline shop capture comes from Build 56. The old tank and shop captures come from Build 57. Simulated accounts, clocks, ad availability and enemy encounters make the comparison reproducible. The gallery contains neither a live Google ad creative nor a live Google sign-in screen.

The owner selected the radial overview with **Find tank** available. The comparison below preserves the two candidates as reviewed. The final Home → Progression route opens the radial view directly and also offers Passives.

## Tank research candidates

![Previous network, radial entry, list entry and Twin upgrade](previews/research.webp)

## Supply Depot

![Build 56 shop, Build 57 shop, Build 58 stock and optional test ad](previews/depot.webp)

## Other tank roles

![Basic, Machine Gun, Sniper, Overseer, Rammer and discovered Prism](previews/families.webp)

## Campaign and menus

![Defeat, enemy demonstration, task progress and offline News](previews/campaign.webp)

The native-previews GitHub Actions artifact carries the original full-size PNGs. The Build 58 harness runs at both 640×320 and 914×411 dp. See the [interaction review](RESEARCH-UX.md) for the purchase path and trade-offs.
