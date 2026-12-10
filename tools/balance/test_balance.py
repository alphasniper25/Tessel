"""Regression gates for the strict build-time configuration (stdlib only)."""
import copy
import json
import unittest

from generate import ASSET, SCHEMA, generate, load, unique


class ConfigurationTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.data, cls.schema = load(ASSET), load(SCHEMA)

    def changed(self, path, value):
        data = copy.deepcopy(self.data)
        node = data
        parts = path.split(".")
        for k in parts[:-1]:
            node = node[k]
        node[parts[-1]] = value
        return data

    def test_invalid_configurations(self):
        cases = [
            ("arsenal.rarity.mythic", 2), ("arsenal.capacity.rearVents", 4),
            ("enemies.impossibleAi.reactionStartTicks", 2), ("enemies.impossibleAi.steeringEnd", .1),
            ("organic.firstPrestigeCounts", 4), ("organic.nextPrestigeCounts", 3),
            ("organic.generalRequiredLayers", 4), ("organic.prestigeCountCap", 2),
            ("organic.bridges.TWIN_TRIPLET_POWER.second","TWIN"),
            ("organic.bridges.TWIN_TRIPLET_POWER.counts",3),
            ("schemaVersion", 1), ("schemaVersion", True), ("global.base.clearSeconds", 0),
            ("abilities.frames.BASIC.profile", "UNKNOWN"),
            ("abilities.frames.BASIC.profile", "MELEE"), ("abilities.profiles.DRONE.boost", "POWER"),
            ("abilities.frames.BASIC.name", "\ninvalid"), ("abilities.curves.recoveryRatio", 4),
            ("shop.upgrades.DAMAGE.basePrice", -1), ("shop.upgrades.DAMAGE.runCap", 26),
            ("shop.upgrades.DAMAGE.maxLevel", 12), ("shop.rarities.COMMON.weight", 51),
            ("shop.maxLuckShift", 26), ("shop.reserveGrowth", 100), ("global.campaign.impossibleRampEnd", 3),
            ("enemies.bossPatterns.rampart.sideGap",12), ("tanks.combat.maxDroneRate",.25),
            ("enemies.types.SLAB.coinChance", 1.1), ("enemies.types.DOT.cost", 0),
            ("enemies.types.TICK.every", 0), ("enemies.phases.lowerHealthShare", .8),
            ("economy.clearBands.STAGE_15.through", 50), ("tanks.frames.BASIC.barrels", 0),
            ("tanks.drones.SWARM.cap", 25), ("global.base.softCapPerPlayer", 50),
            ("global.base.playerHp", 1), ("global.base.playerSpeed", float("nan")),
            ("global.evolution.tierTwo", 14), ("global.base.playerHp", 95),
            ("playtest.xp.level9", 154), ("playtest.rooms.slots", 0), ("playtest.continues.hpPercent", 150),
            ("shop.healBase", 2.5), ("permanent.mastery.ranksPerLayer", 4),
        ]
        for path, value in cases:
            with self.subTest(path=path), self.assertRaises(ValueError):
                generate(self.changed(path, value), self.schema)

    def test_unknown_missing_and_duplicate_stable_ids(self):
        for section in ("frames", "drones"):
            for change in ("extra", "missing"):
                data = copy.deepcopy(self.data)
                rows = data["tanks"][section]
                if change == "extra":
                    rows["EXTRA"] = next(iter(rows.values()))
                else:
                    del rows[next(iter(rows))]
                with self.subTest(section=section, change=change), self.assertRaises(ValueError):
                    generate(data, self.schema)
        with self.assertRaisesRegex(ValueError, "duplicate"):
            json.loads('{"tanks":{"BASIC":{},"BASIC":{}}}', object_pairs_hook=unique)

    def test_deterministic_even_if_json_is_reordered(self):
        original = generate(self.data, self.schema)
        self.assertEqual(original, generate(json.loads(json.dumps(self.data, sort_keys=True)), self.schema))
        self.assertNotEqual(original, generate(self.changed("global.base.clearSeconds", 4), self.schema))

    def test_generated_strings_remain_literals(self):
        source = generate(self.changed("abilities.frames.BASIC.name", 'A "$value" \\ path'), self.schema)
        self.assertIn(r'A \"\$value\" \\ path', source)


if __name__ == "__main__":
    unittest.main()
