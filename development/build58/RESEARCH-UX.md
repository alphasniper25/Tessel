# Tank research design review

The Build 57 network initially fit thousands of small potential research points and offered Fit, Core, zoom, previous/next tank, next purchase and prestige controls. The player rated that experience 2/10. Build 58 keeps the purchased IDs and the five starter lineages while changing how the player finds a decision.

| Interaction | Design evidence | TESSEL implementation |
|---|---|---|
| See the lineage, then research a particular tank | The World of Tanks manual distinguishes vehicle progression from upgrading the selected vehicle’s modules. | The overview fits available roots and descendants. Selecting one tank shows its local neighborhood and personal research. [Developer manual](https://worldoftanks.eu/dcont/fb/manuals/world_of_tanks_game_manual_eu_web.pdf) |
| Preserve specialization without extra accounting | Warframe’s Focus rework gave schools distinct roles and removed the previous capacity pool. | Each exact tank uses its real weapon role, technique, rank prerequisites and current Gems. There is no new purchase currency. [Warframe update 31.5](https://www.warframe.com/en/patch-notes/pc/31-5-0) |
| Expose the decision, collapse travel | Individual Path of Exile players reported hard-to-see highlights and low-impact travel through passive trees. | The next gate or rank is one purchase target with a measured stat change. Passive ranks stay grouped by effect. [Highlight discussion](https://www.reddit.com/r/PathOfExile2/comments/1jatt3n/) · [Pathing discussion](https://www.reddit.com/r/PathOfExile2/comments/1pltcab/my_gripes_about_the_current_poe2_passive_tree/) |

**Candidate A** starts with the connected circular overview. A fresh player with enough Gems can unlock the core, select Twin, unlock Twin and purchase its first gate in four taps. A fifth tap buys the first numeric rank. Before the gate purchase its label explicitly lists the ranks it opens. In the native fixture Twin’s first damage rank shows **1.27 → 1.29** for **3 Gems**. These values come from the production formula on a copy of the current account.

**Candidate B** opens the list first. A player who knows a name has a large direct target, especially after many hulls become visible. Lineage is less apparent on entry. Both candidates reach the same tank workspace. The owner reviewed the native alternatives and selected the radial overview with **Find tank** available. Home → Progression now opens this view directly. **Passives** opens the existing general tree.

The focused header has Back and Find tank. The overview also links to general Passives. The panel presents one purchase action, a compact selector for damage/handling/signature/ability/shared links, and optional licenses. At XP level 10 it exposes the existing prestige confirmation and reset rules. The preview uses true isotropic map scale; the smaller viewport has the same navigation. Pinch/pan and accessibility zoom/fit are available, and Find tank bypasses gestures. The initial view instantiates at most 33 tank roots, plus relevant links. Its rank panel computes the selected next purchase, without instantiating a tree of all deep ranks. The full-detail historical renderer lives in the test source set for comparison.

Research screenshots represent 640×320 and 914×411 dp landscape. Automated clicks and no-overlap bounds cannot establish how easily a new human player understands prestige or shared research. The owner was presented with the actual comparison captures.


The final hit-rectangle audit found **zero pairwise overlaps** among all 33 disclosed hulls at both test sizes. A cached collision adjustment moves overlapping portraits at fit scale. It is recalculated only when the tank set, focus or viewport changes.
