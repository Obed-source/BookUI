// BRAM'S POST: hovers, buttons, tabs and search. Double page: 128 px x 19 lines. Normal book: 114 px x 14 lines.
[book title="Bram's Post" author="Bram" lang=en]
[var gift=off]
[var guard=on]
[colors wood=#6B4320 moss=#4C6B2A wine=#8A2F3C dim=#76603F]

[define t][h2 color={c} line={c}]{n}[/h2][/define]
[define back][center][link page=index color=wood]« Index[/link][/center][/define]
[define a][img=block/short_grass size=16 tint=#6E9A3C][/define]
[define b][img=block/fern size=16 tint=#5B8A3A][/define]
[define floor][row=17][center][use=a][use=b][use=a][img=block/{f} size=16][use=a][use=b][use=a][/center][/define]
[define row][link page={p} color=ink][img={i} size=8][sp=4]{n}[leader=-14 color=faded][right]{k}[/right][/link][/define]
[define shelf]
[img={i} size=16 side=5 hover="[b][color=gold]{n}[/color][/b]\n[color=gray]{d}[/color]"][b]{n}[/b][right][color=wood]{c} c[/color][/right]
[color=dim]{d}[/color]
[/define]
[define tip_diamond_sword][img=diamond_sword size=16][b][color=gold]Dawnblade[/color][/b][br][color=gray]Legendary sword[/color][br][br][color=red]+12 damage[/color][br][color=aqua]+20% speed at dawn[/color][br][br][color=yellow]60 coins[/color][/define]
[define tip_bow][img=bow size=16][b][color=aqua]Longwatch[/color][/b][br][color=gray]Rare bow[/color][br][br][color=red]+9 damage[/color][br][color=green]Arrows never drop[/color][br][br][color=yellow]18 coins[/color][/define]
[define tip_trident][img=trident size=16][b][color=light_purple]Riptide Fang[/color][/b][br][color=gray]Epic trident[/color][br][br][color=red]+14 damage[/color][br][color=aqua]Pulls you in the rain[/color][br][br][color=yellow]90 coins[/color][/define]
[define tip_golden_apple][img=golden_apple size=16][b][color=gold]Golden apple[/color][/b][br][color=red]♥♥♥♥[/color] [color=gray]heals 4[/color][br][color=yellow]♥♥[/color] [color=gray]extra for 2 min[/color][/define]
[define tip_ender_pearl][img=ender_pearl size=16][b][color=green]Ender pearl[/color][/b][br][color=gray]Throw it, be there.[/color][br][color=red]Costs 5 health[/color][/define]
[define tip_totem_of_undying][img=totem_of_undying size=16][b][color=gold]Totem[/color][/b][br][color=gray]Cheats death once.[/color][br][i][color=light_purple]Not for sale.[/color][/i][/define]

[page id=cover]

[h1 color=wood]BRAM'S[/h1]
[h2 color=wine]Trading Post[/h2]

[center][frame=goal icon=emerald* size=52 page=index hover="[color=green]Come in![/color]"][/center]
[if dialog]

[/if]
[center]Welcome, [b]%player_name%[/b][/center]
[center][link page=index][b]Enter the shop[/b][/link][/center]
[if dialog][use=floor f=poppy][/if]

[page id=index]
[use=t c=wood n=Index]

[use=row p=finds i=diamond_sword n="Rare finds" k=3]
[use=row p=stand i=netherite_chestplate n="Armor stand" k=4]
[use=row p=counter i=emerald n="The counter" k=5]
[use=row p=order i=chest n="Your order" k=6]
[use=row p=potions i=potion n="Back room" k=7]
[use=row p=prices i=gold_ingot n=Coins k=8]
[use=row p=find i=spyglass n="Find an item" k=9]
[use=row p=weapons i=bow n=Weapons k=10]
[use=row p=tools i=iron_pickaxe n=Tools k=11]
[use=row p=pantry i=bread n=Pantry k=12]
[if dialog]

[center][i][color=dim]Ask before you touch.[/color][/i][/center]
[use=floor f=dandelion][/if]

[page id=finds]
[use=t c=wine n="Rare finds"]

[if dialog]
[center][img=diamond_sword* size=32 hover=@tip_diamond_sword][sp=8][img=bow* size=32 hover=@tip_bow][sp=8][img=trident* size=32 hover=@tip_trident][/center]

[center][img=golden_apple size=32 hover=@tip_golden_apple][sp=8][img=ender_pearl size=32 hover=@tip_ender_pearl][sp=8][img=totem_of_undying size=32 hover=@tip_totem_of_undying][/center]
[else]
[center][img=diamond_sword size=16 hover=@tip_diamond_sword][sp=12][img=bow size=16 hover=@tip_bow][sp=12][img=trident size=16 hover=@tip_trident][/center]

[center][img=golden_apple size=16 hover=@tip_golden_apple][sp=12][img=ender_pearl size=16 hover=@tip_ender_pearl][sp=12][img=totem_of_undying size=16 hover=@tip_totem_of_undying][/center]
[/if]

[center][i][color=dim]Point at one.[/color][/i][/center]
[if dialog]

[/if]
[use=back]
[if dialog][use=floor f=poppy][/if]

[page id=stand]
[use=t c=wood n="Armor stand"]

[img=netherite_helmet size=24 side=9 hover="[b][color=light_purple]Warden Helm[/color][/b]\n[color=aqua]+3 armor[/color]\n[color=gray]Hears what is behind you.[/color]"][b]Warden Helm[/b]
[color=dim]+3 armor[/color]
[clear]
[img=diamond_chestplate* size=24 side=6 hover="[b][color=aqua]Tide Plate[/color][/b]\n[color=aqua]+8 armor[/color]\n[color=gray]Never rusts.[/color]"][b]Tide Plate[/b]
[color=dim]+8 armor[/color]
[clear]
[img=golden_leggings size=24 side=9 hover="[b][color=gold]Sunlegs[/color][/b]\n[color=aqua]+5 armor[/color]\n[color=gray]Piglins stay calm.[/color]"][b]Sunlegs[/b]
[color=dim]+5 armor[/color]
[clear]
[if dialog]

[center][frame=task icon=golden_helmet hover="[b][color=gold]Full set[/color][/b]\n[color=gray]Wear all three pieces.[/color]\n[color=green]+4 health[/color]"][sp=8][frame=challenge icon=nether_star color=white hover="[b][color=light_purple]Star of the post[/color][/b]\n[color=gray]Not earned yet.[/color]"][/center]
[use=floor f=dandelion][/if]

[page id=counter]
[use=t c=wood n="The counter"]

[center][frame=goal icon=emerald page=order hover="[color=green]Buy[/color]\n[color=gray]Go to your order.[/color]"][sp=6][frame=goal icon=gold_ingot page=prices hover="[color=gold]Sell[/color]\n[color=gray]See what we pay.[/color]"][sp=6][frame=goal icon=spyglass page=find hover="[color=aqua]Search[/color]\n[color=gray]Find any item.[/color]"][/center]

[tabs style=buttons]
[link page=weapons hover="[color=gray]Open the weapon shelf[/color]"]Weapons[/link]
[link page=tools hover="[color=gray]Open the tool shelf[/color]"]Tools[/link]
[/tabs]

[link page=pantry hover="[color=gray]Bread, honey, pearls[/color]"][b]Fill my bag[/b][/link]
[link cmd="/spawn" hover="[color=yellow]/spawn[/color]"]Back to spawn[/link]
[link copy="play.example.com" hover="[color=gray]Copies the address[/color]"]Copy the address[/link]
[if dialog]

[use=back]
[use=floor f=poppy][/if]

[page id=order]
[use=t c=wine n="Your order"]

[b]Gift wrap[/b][toggle var=gift hover="[color=gray]Click to change[/color]"]
[b]Hire a guard[/b][toggle var=guard hover="[color=gray]Click to change[/color]"]

[center][if on=gift][img=pink_shulker_box size=32][else][img=chest size=32][/if][if on=guard][sp=10][img=iron_golem_spawn_egg size=32][/if][/center]

[center][if on=gift][color=wine]Wrapped in pink[/color][else][color=dim]Plain chest[/color][/if][/center]
[center][if on=guard][color=ok]The golem walks with you[/color][else][color=bad]You walk alone[/color][/if][/center]
[if dialog]

Total[right][b][color=wood][if on=gift][if on=guard]29[else]17[/if][else][if on=guard]26[else]14[/if][/if] coins[/color][/b][/right]
[use=floor f=dandelion][/if]

[page id=potions]
[use=t c=wine n="Back room"]

[tabs active=0]
[link show=potions]Brews[/link]
[link show=books]Books[/link]
[link show=maps]Maps[/link]
[/tabs]

[use=shelf i=honey_bottle n=Honey c=3 d="Cures poison"]
[use=shelf i=dragon_breath n=Breath c=70 d="Do not inhale"]
[use=shelf i=experience_bottle n=Wisdom c=20 d="Smash it, learn"]
[if dialog]

[use=back]
[use=floor f=poppy][/if]

[page id=books hidden]
[use=t c=wine n="Back room"]

[tabs active=1]
[link show=potions]Brews[/link]
[link show=books]Books[/link]
[link show=maps]Maps[/link]
[/tabs]

[use=shelf i=enchanted_book* n=Fortune c=80 d="More from each ore"]
[use=shelf i=writable_book n=Diary c=5 d="Empty, for now"]
[use=shelf i=knowledge_book n=Recipes c=12 d="Forty stews"]
[if dialog]

[use=back]
[use=floor f=poppy][/if]

[page id=maps hidden]
[use=t c=wine n="Back room"]

[tabs active=2]
[link show=potions]Brews[/link]
[link show=books]Books[/link]
[link show=maps]Maps[/link]
[/tabs]

[use=shelf i=filled_map n="Sea chart" c=30 d="An X on the reef"]
[use=shelf i=compass n=Compass c=8 d="Points at home"]
[use=shelf i=recovery_compass n=Echo c=65 d="Where you fell"]
[if dialog]

[use=back]
[use=floor f=poppy][/if]

[page id=prices]
[use=t c=wood n=Coins]

[tabs active=0]
[link show=prices]We buy[/link]
[link show=sell]We sell[/link]
[/tabs]

[table]
| Item | Coins |
|:--|--:|
| [img=iron_ingot size=8] Iron | 2 |
| [img=gold_ingot size=8] Gold | 5 |
| [img=emerald size=8] Emerald | 9 |
| [img=diamond size=8] Diamond | 25 |
[/table]
[if dialog]

[center][i][color=dim]No haggling on Mondays.[/color][/i][/center]
[use=floor f=dandelion][/if]

[page id=sell hidden]
[use=t c=wood n=Coins]

[tabs active=1]
[link show=prices]We buy[/link]
[link show=sell]We sell[/link]
[/tabs]

[table]
| Item | Coins |
|:--|--:|
| [img=bread size=8] Bread | 1 |
| [img=arrow size=8] 16 arrows | 3 |
| [img=ender_pearl size=8] Pearl | 22 |
| [img=saddle size=8] Saddle | 35 |
[/table]
[if dialog]

[center][i][color=dim]Smile and it is cheaper.[/color][/i][/center]
[use=floor f=dandelion][/if]

[page id=find]
[use=t c=wood n="Find an item"]

[if dialog]
[search rows=12 hint="Search items"]
[link page=weapons icon=iron_sword note="14 c" tags="blade melee" hover="[img=iron_sword size=16][b][color=gold]Iron sword[/color][/b]\n[color=gray]14 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Iron sword[/link]
[link page=weapons icon=diamond_sword note="60 c" tags="diamond sword melee" hover="[img=diamond_sword size=16][b][color=gold]Dawnblade[/color][/b]\n[color=gray]60 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Dawnblade[/link]
[link page=weapons icon=bow note="18 c" tags="ranged arrows" hover="[img=bow size=16][b][color=gold]Bow[/color][/b]\n[color=gray]18 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Bow[/link]
[link page=weapons icon=crossbow note="26 c" tags="ranged arrows" hover="[img=crossbow size=16][b][color=gold]Crossbow[/color][/b]\n[color=gray]26 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Crossbow[/link]
[link page=weapons icon=trident note="90 c" tags="sea throw ranged" hover="[img=trident size=16][b][color=gold]Trident[/color][/b]\n[color=gray]90 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Trident[/link]
[link page=tools icon=iron_pickaxe note="12 c" tags="mine ore" hover="[img=iron_pickaxe size=16][b][color=gold]Pickaxe[/color][/b]\n[color=gray]12 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Pickaxe[/link]
[link page=tools icon=diamond_pickaxe note="55 c" tags="mine ore" hover="[img=diamond_pickaxe size=16][b][color=gold]Gem pickaxe[/color][/b]\n[color=gray]55 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Gem pickaxe[/link]
[link page=tools icon=iron_axe note="11 c" tags="wood chop" hover="[img=iron_axe size=16][b][color=gold]Iron axe[/color][/b]\n[color=gray]11 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Iron axe[/link]
[link page=tools icon=shears note="4 c" tags="wool sheep" hover="[img=shears size=16][b][color=gold]Shears[/color][/b]\n[color=gray]4 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Shears[/link]
[link page=tools icon=fishing_rod note="6 c" tags="fish" hover="[img=fishing_rod size=16][b][color=gold]Fishing rod[/color][/b]\n[color=gray]6 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Fishing rod[/link]
[link page=pantry icon=bread note="1 c" tags="food eat" hover="[img=bread size=16][b][color=gold]Bread[/color][/b]\n[color=gray]1 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Bread[/link]
[link page=pantry icon=baked_potato note="1 c" tags="food eat" hover="[img=baked_potato size=16][b][color=gold]Baked potato[/color][/b]\n[color=gray]1 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Baked potato[/link]
[link page=pantry icon=golden_apple note="40 c" tags="food heal" hover="[img=golden_apple size=16][b][color=gold]Gold apple[/color][/b]\n[color=gray]40 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Gold apple[/link]
[link page=pantry icon=honey_bottle note="3 c" tags="food drink poison" hover="[img=honey_bottle size=16][b][color=gold]Honey[/color][/b]\n[color=gray]3 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Honey[/link]
[link page=pantry icon=ender_pearl note="22 c" tags="travel teleport" hover="[img=ender_pearl size=16][b][color=gold]Ender pearl[/color][/b]\n[color=gray]22 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Ender pearl[/link]
[link page=tools icon=compass note="8 c" tags="travel find" hover="[img=compass size=16][b][color=gold]Compass[/color][/b]\n[color=gray]8 coins[/color]\n[color=yellow]Click: see the shelf[/color]"]Compass[/link]
[/search]

[use=back]
[else]
[search rows=9]
[link page=weapons note="14 c"]Iron sword[/link]
[link page=weapons note="60 c"]Dawnblade[/link]
[link page=weapons note="18 c"]Bow[/link]
[link page=weapons note="26 c"]Crossbow[/link]
[link page=weapons note="90 c"]Trident[/link]
[link page=tools note="12 c"]Pickaxe[/link]
[link page=tools note="55 c"]Gem pickaxe[/link]
[link page=tools note="11 c"]Iron axe[/link]
[link page=tools note="4 c"]Shears[/link]
[/search]
[use=back]
[/if]

[page id=weapons]
[use=t c=wine n=Weapons]

[use=shelf i=iron_sword n="Iron sword" c=14 d="Good first blade"]
[use=shelf i=diamond_sword n=Dawnblade c=60 d="For the brave"]
[use=shelf i=bow n=Bow c=18 d="Arrows not included"]
[if dialog][use=shelf i=trident n=Trident c=90 d="Comes back wet"]

[use=back]
[use=floor f=poppy][/if]

[page id=tools]
[use=t c=wood n=Tools]

[use=shelf i=iron_pickaxe n=Pickaxe c=12 d="Digs all day"]
[use=shelf i=shears n=Shears c=4 d="Sheep know them"]
[use=shelf i=fishing_rod n="Fishing rod" c=6 d="Patience is extra"]
[if dialog][use=shelf i=compass n=Compass c=8 d="Points at home"]

[use=back]
[use=floor f=dandelion][/if]

[page id=pantry]
[use=t c=moss n=Pantry]

[use=shelf i=bread n=Bread c=1 d="Baked this morning"]
[use=shelf i=golden_apple n="Gold apple" c=40 d="Heals almost all"]
[use=shelf i=honey_bottle n=Honey c=3 d="Cures poison"]
[if dialog][use=shelf i=ender_pearl n="Ender pearl" c=22 d="Throw, then hold on"]

[use=back]
[use=floor f=poppy][/if]
