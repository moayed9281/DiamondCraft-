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
