---
name: tessel-balance
description: Tune TESSEL game balance, prices, difficulty or combat values using deterministic checks.
---

# Balance

Edit the balance asset and use the existing generator and schema. Validate with `python -B tools/balance/generate.py --check` after regenerating, and `python -B -m unittest discover -s tools/balance`. Compare matching seeded runs and scenarios from development/SIMULATION_GUIDE.md. Kotlin balance constants are compiled. Keep live reload out of shared, saved or ranked sessions.
