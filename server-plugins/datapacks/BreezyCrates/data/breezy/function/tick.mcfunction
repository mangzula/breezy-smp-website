# Rotate the crate block displays slowly and give each tier its own particle aura.
execute as @e[type=minecraft:block_display,tag=breezy_crate_model] at @s run tp @s ~ ~ ~ ~1 ~

execute as @e[type=minecraft:block_display,tag=breezy_crate_combat] at @s run particle minecraft:dust{color:[1.0,0.18,0.12],scale:0.9} ~0.5 ~1.05 ~0.5 0.22 0.25 0.22 0 1 force
execute as @e[type=minecraft:block_display,tag=breezy_crate_elite] at @s run particle minecraft:dust{color:[0.68,0.22,1.0],scale:0.9} ~0.5 ~1.05 ~0.5 0.22 0.25 0.22 0 1 force
execute as @e[type=minecraft:block_display,tag=breezy_crate_breeze] at @s run particle minecraft:dust{color:[0.18,0.88,1.0],scale:0.9} ~0.5 ~1.05 ~0.5 0.22 0.25 0.22 0 1 force
