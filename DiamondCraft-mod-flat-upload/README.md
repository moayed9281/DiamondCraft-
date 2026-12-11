DiamondCraft-mod (Fabric 1.21.11) - flat layout: every file lives in the repo root.
Build: GitHub Actions (see build.yml - it must be placed at .github/workflows/build.yml)
Commands: /deposit, /ability info, /ability use. Key: R (rebindable).

/withdraw strength -> turns 0.5 strength into a bottle. /withdraw heart -> turns 1 Diamond Heart into an item (right-click to use it again).
/withdrawal works as an alias.

/withdraw heart [amount] and /withdraw strength [amount] (e.g. /withdraw heart 2). Diamond Hearts show cyan on the heart bar.

TEAMS: /dcteam add <player> (they type /dcteam accept), /dcteam leave, /dcteam list. Max 5 per team.
Teammates can still kill each other, but the killer gets NO heart / ability reward. The victim still loses a heart/strength.
Hearts and kill rewards only work while you are at FULL strength right now. /withdraw strength is blocked while you hold hearts.

KILL REWARDS (one player kill = one step of the stage you are in; teammates give nothing):
  strength not full  -> +1.0 strength (3 kills = max)
  strength full      -> +1 Diamond Heart (max 5)
  hearts full        -> +1 ability level (unlocks at level 1, max 3)

DEATH DROPS (any cause of death): below full strength you lose 0.5 strength and a Diamond Strength Bottle drops where you died;
at full strength you lose 1 Diamond Heart (if you have one) and a Diamond Heart item drops. Abilities are never lost.
Killing a teammate: no reward AND nothing is lost/dropped (so teammates can't farm the drops).

NOTE: the team command is /dcteam because vanilla already has an op-only /team (scoreboard teams).

RANDOM EVENTS (one at a time): every 20-30 minutes a random event starts automatically, OR an op can trigger one with
/dcevent start <fortune|doublestrength|doublehearts|doublediamonds|speed> [minutes]. /dcevent stop (op), /dcevent toggle (op - turns the automatic random trigger on/off; manual starts still work either way) and /dcevent info (anyone).
  fortune        - mining ore drops 0-3 bonus items (like Fortune II). Does not check Silk Touch, so it also applies then.
  doublestrength - player kills give double strength while you are not maxed
  doublehearts   - player kills give 2 Diamond Hearts instead of 1
  doublediamonds - diamond ore drops 2 diamonds instead of 1
  speed          - everyone online gets Speed II for the event's duration

NO VANILLA STRENGTH: Strength potions (normal, splash, lingering, tipped arrows) are deleted from any inventory twice a second, and the Strength effect is removed.
Switches at the top of DiamondStrength.java: BLOCK_VANILLA_STRENGTH, REMOVE_STRENGTH_EFFECT.

CHRISTMAS UPDATE (until Dec 31, 2026): snow around every player in the overworld; /christmas (or /xmas) opens the Daily Rewards calendar: 7 days per page with Next/Previous page buttons.
Every day is a mystery gift with a RANDOM reward from POOL (diamonds, strength bottles, hearts, food, ingots...). Every 7th day = Grand Prize: a Diamond Heart + 2 more random rewards.
Each date can only be claimed on that date; a skipped day is lost forever. Day 1 = the day the server first runs the update (or set START_DAY in Christmas.java). Progress is saved in config/christmas_claims.json.
To REMOVE the update: delete Christmas.java and the line 'Christmas.init();' in DiamondStrength.java (or set ENABLED = false in Christmas.java).

MENU ART: the Christmas menu uses custom item models. Every xmas_*.png in the repo root becomes an item model automatically (build.gradle generates the model files); xmas_*.png.mcmeta makes a texture animated. They are shown by setting the item_model component in Christmas.java (model("xmas_name")).

REAL SNOW: Christmas.java makes every overworld biome cold (Fabric biome modification, applied when the server starts and only while the event is active) and keeps the weather on 'rain' (= snow). Snow piles up and water freezes, and chunks generated during the event get snow/ice too - that stays after the event. Set REAL_SNOW = false to turn it off. Commands: /christmas and /xmas (lowercase).

SNOW MELT: after LAST_DAY, restart the server once. Biomes go back to normal and for MELT_DAYS days snow layers and surface ice (ice on water) melt around players (vanilla snowy biomes are left alone). If the server is NOT restarted the weather is held clear until you restart.

SNOW AT NIGHT: with SNOW_ONLY_AT_NIGHT = true (Christmas.java) it snows from NIGHT_START to NIGHT_END (in-game time) and the weather is cleared in the day; during the day snow layers and surface ice melt around players. Set it to false for snow all the time.

SNOW SCHEDULE (latest): real snow falls at night only; in the morning a few snowflake particles fall; the snow on the ground is NOT melted until MELT_FROM (Dec 31). From MELT_FROM no new snow falls and snow layers/surface ice melt around players for MELT_DAYS days. Restart the server once after Dec 31 so the biomes become normal.
