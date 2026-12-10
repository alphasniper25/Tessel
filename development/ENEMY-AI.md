# Enemy tactics

The master balance asset defines enemy roles under enemies.roleAi. Each existing enemy keeps its saved Bestiary ID, geometry, movement routine, attacks, spawn cost and rewards. The role chooses how to approach, predict, maintain distance, react to projectiles and use nearby allies. Scripted boss phases, stationary turrets, charges and encounter-specific behavior keep their existing controls.

| Role | Main behavior | Roster examples |
| --- | --- | --- |
| Pursuer | Closes distance and offsets its approach when allies crowd one side | Dot, Halfling, Cinder |
| Interceptor | Leads visible movement and commits to a projected approach or telegraphed charge | Pip, Dasher, Stalker, Lancer |
| Flanker | Uses wider side offsets and the less crowded approach | Wisp, Sliver, Shredder, Pendulum |
| Marksman | Maintains a firing distance and locks a predictive shot before firing | Tick, Venom, Hexarch |
| Suppressor | Covers wider lanes and retains existing fans, rings and turret patterns | Fanner, Bloom, Spindle, Sentinel, Frost, Controller |
| Evasive | Retains authored movement while reacting more often to nearby shots | Drifter, Maze Runner, Slipstream |
| Defender | Screens nearby marksmen and support bodies where its own movement allows | Halver, Drone, Rampart |
| Support | Uses its existing support effect from behind nearby frontline bodies | Brood, Apiary |
| Heavy assault | Closes from a narrower angle and gives up most evasion | Slab, Quartern, Ember, Core |

The host predicts from observed displacement and never consults input. Aim error and dodge chance use a deterministic sample independent of the combat RNG. The four difficulties set their own near and far reaction intervals, prediction horizons, coordination, aim error and dodge chances. On the higher difficulties the director modestly favors complementary successive groups while charging the same threat costs. Boss attacks still use their authored phases and warning windows.

## Adding an enemy

1. Keep existing type IDs intact. Append the new type to Bestiary and the enemy tuning table, preserving the saved type order.
2. Add exactly one entry under enemies.roleAi.roster with the best fitting role. Select its existing movement and attack components independently in Bestiary.
3. Reuse an existing role. Change the role tuning only if all enemies assigned to it need the adjustment. Keep a boss or special encounter's unique effects in its authored routine.
4. Regenerate the Kotlin balance bindings and run the balance schema checks. Verify the new type's telegraph, reach, physical movement and attack timing in a developer arena and use the enemy-role matrix for paired tests.

## Interpreting diagnostics

Decision cost includes the local grid and movement observations at refresh time and each scheduled tactical decision. Projectile checks count sampled nearby bullets, with a fixed maximum per spatial cell. A dodge counts when the same predicted threat is still live after crossing the forecast contact window and did not hit that enemy. An interception counts when a pilot takes contact damage from an interceptor with a pending lead plan. Hostile accuracy counts accepted player hits per spawned hostile shot. These counters and visual samples are host-side tools. They are excluded from campaign saves and multiplayer messages.
