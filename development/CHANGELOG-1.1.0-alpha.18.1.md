# Alpha.18.1 / Build 49 — H11 + S13 source candidate

Build 48 passed Android regression, native previews and intermediate APK assembly in run 46236646474. Its immutable source and dedicated baseline branch remain preserved. No new APK is authorized yet.

- H11: native Tessel theme, existing flat geometric TankArt, left navigation, central equipped tank, separate solo/co-op launch cards on the right, separate wallet chips.
- S13: reusable landscape storefront cards; featured, skins, parts, effects, real-money bundles, separate Gold and Gems tabs, optional free supplies. Existing garage becomes an equip/loadout route; cosmetics purchased from a single ledger transaction.
- Ledger v4 reads v1–3. Existing research cores become gold 1:1, unspent legacy garage credits merged once 1:1 and ownership retained. Existing gold reward curve unchanged, two premium existing paint offers provisionally cost gems; existing ownership remains valid. No changes to campaign coins, combat, skill IDs, checkpoints or wire protocol.
- Daily supplies: seven-day forgiving calendar, actual local debug-only claim path, persisted UTC day and no duplicate or backwards claims; release requires trusted server time. Local clock is not a trusted authority.
- Cash prices, bundle and effect cards, and opt-in rewarded ads are previews only: no purchase, advertisement, effect entitlement or reward callback enabled. Limits configured 3 gold ads/day and 1 gem ad/day; future service must enforce. No live purchase or ad SDK enabled.
- New economy tests and native preview test added; regression and visual outputs not yet verified.
- Build 49 reserved, source-only workflow; signing remains gated by pinned certificate and official verification.

## Build authorization
Owner explicitly authorized Build 49 APK after successful source regression and native screenshots (run 46239240891). Preserve Google sign-in and Google Play placeholders, Settings developer toggle and Developer Options. CI repeats validation before intermediate debug assembly. Permanent signing and installation compatibility remain separate mandatory gates.
