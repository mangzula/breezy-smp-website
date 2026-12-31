# Slowly rotate the decorative crate chest displays.
execute as @e[type=minecraft:block_display,tag=breezy_crate_visual] at @s run tp @s ~ ~ ~ ~1 ~

# Tier-colored ambient particles.
execute as @e[type=minecraft:block_display,tag=breezy_crate_visual_combat] at @s run particle minecraft:dust{color:[1.0,0.18,0.12],scale:0.9} ~0.5 ~0.85 ~0.5 0.18 0.22 0.18 0 1 force
execute as @e[type=minecraft:block_display,tag=breezy_crate_visual_elite] at @s run particle minecraft:dust{color:[0.68,0.22,1.0],scale:0.9} ~0.5 ~0.85 ~0.5 0.18 0.22 0.18 0 1 force
execute as @e[type=minecraft:block_display,tag=breezy_crate_visual_breeze] at @s run particle minecraft:dust{color:[0.18,0.88,1.0],scale:0.9} ~0.5 ~0.85 ~0.5 0.18 0.22 0.18 0 1 force
