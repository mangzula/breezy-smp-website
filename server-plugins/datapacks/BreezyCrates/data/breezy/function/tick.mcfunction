# Animate the separate model pieces and add tier-colored energy effects.
execute as @e[type=minecraft:block_display,tag=breezy_crate_visual] at @s run tp @s ~ ~ ~ ~1 ~

# Combat: red sparks and a warm energy pulse.
execute as @e[type=minecraft:block_display,tag=breezy_crate_visual_combat] at @s run particle minecraft:dust{color:[1.0,0.12,0.08],scale:1.15} ~ ~0.15 ~ 0.12 0.16 0.12 0.01 1 force
execute as @e[type=minecraft:block_display,tag=breezy_crate_visual_combat,tag=!breezy_crate_spark_done] at @s run tag @s add breezy_crate_spark_done

# Elite: violet energy sparks.
execute as @e[type=minecraft:block_display,tag=breezy_crate_visual_elite] at @s run particle minecraft:dust{color:[0.72,0.18,1.0],scale:1.15} ~ ~0.15 ~ 0.12 0.16 0.12 0.01 1 force

# Breeze: cyan energy sparks.
execute as @e[type=minecraft:block_display,tag=breezy_crate_visual_breeze] at @s run particle minecraft:dust{color:[0.12,0.88,1.0],scale:1.15} ~ ~0.15 ~ 0.12 0.16 0.12 0.01 1 force
