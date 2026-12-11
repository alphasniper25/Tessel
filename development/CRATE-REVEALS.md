# Crate presentation and receipts

The Standard and Legendary crates share `R4CrateArt` and `R4CrateReveal`. A `CrateDesign` selects a themed set of two-tone geometry, lid and burst accents. The renderer draws in normalized coordinates. A future design can add its panel and lid in the same coordinate system and reuse the progress-driven lift, ring and reward reveal.

The Shop displays prices and odds from market quotes. After a successful checkout, it reads the same persisted receipt that a restarted Shop reads. The reveal takes the equipment rewards as input, displays each item with the shared equipment renderer, and offers a final collection with an inspector. Animated state is saveable within the activity. A fresh process can show the receipt again. Speed up, Skip All and Back during the animation change the visual presentation only. The final Close acknowledges that receipt by its first item ID.

Reusable developer previews can call `R4CrateReveal` with prepared Rare or Mythic equipment. The preview callback can simply dismiss the dialog, because a preview has no purchase receipt to acknowledge.
