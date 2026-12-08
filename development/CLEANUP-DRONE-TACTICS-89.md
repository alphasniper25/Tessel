# Source-only follow-up: cleanup and automatic drone tactics (reserved Build 89)

Base: signed Build 88 source 38ad3c2569ad4545e761c6e95e599a3d828eda65. The owner likes the Pendulum Twins and wants to retain every current boss design, while designing a later major update. No APK, no signing, no release, no deployment.

## Cleanup
The old global chase condition required BOTH eight seconds of cleanup AND at most three enemies. The green Drifter (diamond, Move.BOUNCE) could therefore continue roaming and remain off-camera. At the end of the ordinary wave, Drifters immediately seek the closest living visible pilot. With all pilots cloaked, cleanup movement still approaches a living pilot but does not grant ranged attacks a visible target. All last-three regular enemies chase immediately; remaining larger crowds chase after the existing grace. Return off-map enemies to valid coordinates alive and use a 165-unit/s minimum cleanup speed. Do not change their normal wave behavior or damage/hull.

## Drone targeting
All five drone frames (Overseer, Overlord, Swarm, Mothership, Dreadnought) get automatic distribution from the first unlocked drone. Each owner independently assigns its available attacking drones to living, damageable enemies inside its existing command radius. Cover separate enemies before reinforcing one, prefer close targets at equal assigned count, modest previous-target commitment, replan every eight ticks, retarget invalid targets immediately on the next simulation tick using stable entity IDs. A single enemy gets the whole available assault wing; no artificial single-target damage cap. Existing contact damage, durability, respawn, capacity, upgrades, manual leader and guard/interception behavior are retained. Focus reserves its existing even slots, Guard and manual modes are not overridden. Fixed scratch arrays and host-authoritative simulation; no new serialized state or wire fields.

## Validation
New CleanupDrone89Test covers all difficulty modes, wave vs cleanup behavior, larger crowds/off-map recovery, all drone frames, assignment balance, death/pool compaction, command range, manual/guard/focus and two independently controlled co-op wings. Existing Android, balance, relay and native visual checks run on the separate source-only branch. No claims of completed checks until results arrive. No APK job in this workflow.
