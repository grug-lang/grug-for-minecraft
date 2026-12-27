Generated from mod_api.json by mod_api_catalog.py; do not edit. Descriptions are in mod_api.json.

# Entities

## Benchmark
export tick(ctx: TestTickContext)

## Block
export break_speed(ctx: BreakSpeedContext, player: Player)
export can_place(ctx: BlockPlaceContext, world: Level, x: number, y: number, z: number, face: number)
export dispensed(world: Level, x: number, y: number, z: number)
export display_tick(ctx: DisplayTickContext, world: Level, x: number, y: number, z: number)
export exploded(world: Level, x: number, y: number, z: number)
export gui_button(world: Level, x: number, y: number, z: number, player: Player, button: string)
export harvest(ctx: HarvestContext, world: Level, x: number, y: number, z: number)
export init(ctx: BlockInitContext)
export on_break(world: Level, x: number, y: number, z: number)
export placed(world: Level, x: number, y: number, z: number, placer: Player)
export primed_expired(world: Level, primed: PrimedBlock)
export primed_tick(world: Level, primed: PrimedBlock)
export projectile_hit(world: Level, x: number, y: number, z: number, burning: bool)
export shape(ctx: ShapeContext, world: Level, x: number, y: number, z: number)
export use(ctx: BlockUseContext, world: Level, x: number, y: number, z: number, player: Player)

## BlockEntity
export add_item(item: Item, damage: number, count: number, from_side: number, add: bool, response: AddResponse)
export extract_item(from_side: number, remove: bool, response: ExtractResponse)
export get_liquid(response: LiquidResponse)
export get_liquid_amount(response: LiquidResponse)
export get_liquid_capacity(response: LiquidResponse)
export init(ctx: BlockEntityInitContext)
export item_extracted(slot: number, amount: number)
export item_inserted(slot: number, amount: number)
export offer_liquid(liquid: string, amount: number, from_side: number, fill: bool, response: LiquidResponse)
export offer_liquid_here(liquid: string, amount: number, from_side: number, fill: bool, response: LiquidResponse)
export on_neighbor_change()
export output_taken(amount: number)
export render(ctx: RenderContext)
export render_bounds(ctx: RenderBoundsContext)
export render_frame(ctx: RenderFrameContext)
export take_liquid(amount: number, take: bool, response: LiquidResponse)
export take_liquid_here(amount: number, take: bool, response: LiquidResponse)
export tick()
.add_item(item: Item, damage: number, count: number, from_side: number, add: bool) number
.append_saved_list_record(name: string) number
.ask_extract_item(from_side: number) number
.block_pos() BlockPos
.consume_crafting_ingredients(start_slot: number)
.count_item_in_inventory(item: Item, damage: number) number
.extract_energy(max: number) number
.extract_item_from_inventory(item: Item, damage: number, amount: number) number
.extract_item_into(destination: BlockEntity, destination_slot: number, from_side: number) number
.get_crafting_result_count() number
.get_crafting_result_damage() number
.get_crafting_result_item() Option[Item]
.get_crafting_result_stack() Option[ItemStack]
.get_custom_name() Option[string]
.get_energy_stored() number
.get_forward() number
.get_inventory_size() number
.get_item_count_in_slot(slot: number) number
.get_item_damage_in_slot(slot: number) number
.get_item_in_slot(slot: number) Option[Item]
.get_item_stack_in_slot(slot: number) Option[ItemStack]
.get_liquid() Option[string]
.get_liquid_amount() number
.get_liquid_capacity() number
.get_saved_list_item(name: string, index: number) Option[Item]
.get_saved_list_number(name: string, index: number, key: string) number
.get_saved_list_size(name: string) number
.get_saved_list_stack(name: string, index: number) Option[ItemStack]
.get_saved_number(name: string) number
.get_saved_string(name: string) Option[string]
.get_store() Store
.get_up() number
.get_viewer_count() number
.insert_item_into_inventory(item: Item, damage: number, amount: number, from_side: number, insert: bool) number
.is_power_receiver() bool
.is_slot_extractable(slot: number) bool
.is_slot_insertable(slot: number) bool
.level() Level
.offer_liquid(liquid: string, amount: number, from_side: number, fill: bool) number
.offer_liquid_here(liquid: string, amount: number, from_side: number, fill: bool) number
.orient_to(placer: Player)
.receive_energy(amount: number) number
.redraw()
.remove_saved_list_record(name: string, index: number)
.set_item_count_in_slot(slot: number, count: number)
.set_item_damage_in_slot(slot: number, damage: number)
.set_item_in_slot(slot: number, item: Item, count: number)
.set_item_stack_in_slot(slot: number, stack: ItemStack)
.set_light(value: number)
.set_orientation(forward: number, up: number)
.set_redstone_output(face: number, strength: number)
.set_saved_list_item(name: string, index: number, item: Item)
.set_saved_list_number(name: string, index: number, key: string, value: number)
.set_saved_list_stack(name: string, index: number, stack: ItemStack)
.set_saved_number(name: string, value: number)
.set_saved_string(name: string, value: string)
.take_crafting_result(amount: number) number
.take_item_from_slot(slot: number, amount: number) number
.take_liquid(amount: number, take: bool) number
.take_liquid_here(amount: number, take: bool) number
.turn(axis: number)
.update_recipe_output(start_slot: number)

## Item
export entity_exploded(level: Level, item_entity: ItemEntity)
export entity_tick(level: Level, item_entity: ItemEntity)
export gui_button(ctx: ItemUseContext, player: Player, stack: ItemStack, button: string)
export gui_closed(ctx: ItemUseContext, player: Player, stack: ItemStack)
export hit_entity(level: Level, target: Entity, player: Player, stack: ItemStack)
export init(ctx: ItemInitContext)
export item_icon(ctx: ItemIconContext, stack: ItemStack)
export tooltip(ctx: ItemTooltipContext, stack: ItemStack)
export use(ctx: ItemUseContext, player: Player, stack: ItemStack)

## Overlay
export click(ctx: OverlayClickContext)
export key(ctx: OverlayKeyContext)
export render(ctx: OverlayRenderContext)
export render_hud(ctx: OverlayHudContext)
export render_world(ctx: OverlayWorldContext)
export screen_click(ctx: OverlayClickContext)
export screen_closed()
export screen_init(ctx: ScreenInitContext)
export screen_key(ctx: OverlayKeyContext)
export screen_list_row(ctx: ListRowResponse)
export screen_render(ctx: OverlayRenderContext)
export screen_scroll(ctx: OverlayScrollContext)
export screen_widget_changed(ctx: ScreenWidgetContext)
export scroll(ctx: OverlayScrollContext)
export world_binding(ctx: OverlayWorldBindingContext)
export world_key(ctx: OverlayWorldKeyContext)

## Server
export chest_loot(ctx: ChestLootContext, chest: string)
export craft_result(ctx: CraftingContext)
export generate_chunk(world: Level, chunk_x: number, chunk_z: number)
export init()
export item_crafted(player: Player, stack: ItemStack)
export item_picked_up(player: Player, stack: ItemStack)
export tick()
export villager_trades(ctx: VillagerTradeContext, profession: number)
.get_level(dimension: string) Option[Level]
.get_store() Store

## Test
export init(ctx: TestInitContext)
export tick(ctx: TestTickContext)
.is_reference() bool
.loader_name() string
.on_dedicated_server() bool
.overlay_supported() bool
.owned_screens_supported() bool
.placed_supported() bool
.registers_mod_recipes() bool
.repeat_events_enabled() bool
.screenshots_supported() bool
.text_field_typing_supported() bool
.world_overlay_supported() bool

# Classes

## AddResponse
.accept_into_slot(slot: number)
.refuse()

## BlockDrop
.count() number
.damage() number
.item() Item

## BlockEntityInitContext
.set_extractable_slots(first: number, last: number)
.set_insertable_slots(first: number, last: number)
.set_power_receiver(max_stored: number)

## BlockInitContext
.add_listed_stack() Store
.set_block_entity(entity_string: entity)
.set_custom_render()
.set_display_tick()
.set_drops_nothing()
.set_explosion_resistance(value: number)
.set_face_metadata()
.set_flat_lighting()
.set_frame_render()
.set_frame_render_bounds()
.set_hardness(value: number)
.set_harvest_tool(tool_class: string, harvest_level: number)
.set_inventory_size(size: number)
.set_light(value: number)
.set_liquid(liquid: string)
.set_material(material_name: string)
.set_opaque_cube()
.set_replaceable()
.set_shape()
.set_slab()
.set_stairs()
.set_untargetable()

## BlockPlaceContext
.refuse()

## BlockPos
.above_n(n: number) BlockPos
.center() Vec3
.x() number
.y() number
.z() number

## BlockUseContext
.decline_use()
.get_face() number
.is_sneaking() bool
.replace_held_item(item: Item)
.take_held_item()

## BreakSpeedContext
.get_harvest_level() number
.get_speed() number
.set_speed(speed: number)

## Chat
Chat.send(text: string)

## ChestLootContext
.add(stack: ItemStack, min: number, max: number, weight: number)

## Color
Color.rgb(r: number, g: number, b: number) Color
Color.rgba(r: number, g: number, b: number, a: number) Color

## Config
.bool(key: string) bool
.color(key: string) Color
.number(key: string) number

## CraftingContext
.get_damage(slot: number) number
.get_item(slot: number) Option[Item]
.set_result(stack: ItemStack)

## DisplayTickContext
.add_dust(x: number, y: number, z: number, color: Color)
.add_particle(name: string, x: number, y: number, z: number, vx: number, vy: number, vz: number)
.random() number

## Entity
.damage(amount: number)
.get_delta_movement() Vec3
.health() number
.set_delta_movement(vec3: Vec3)
.set_on_fire(seconds: number)
.set_sheep_color(color: number)
.spawn(level: Level)

## ExtractResponse
.give_crafting_result()
.give_crafting_result_consumed()
.give_from_slot(slot: number, amount: number)
.refuse()

## File
.entry_count(path: string) number
.entry_name(path: string, index: number) string
.exists(path: string) bool
.read_text(path: string) Option[string]
.try_write_text(path: string, text: string) bool
.write_text(path: string, text: string)
File.open(root: resource) File

## GUI
.add_aligned_text(text: string, x: number, y: number, color: Color, align: number, scale: number)
.add_button(name: string, text: string, x: number, y: number, width: number, height: number)
.add_crafting_grid(start_slot: number, x: number, y: number)
.add_crafting_result(x: number, y: number)
.add_cycle_button(name: string, text: string, x: number, y: number, width: number, height: number)
.add_filtered_block_slot(block_entity: BlockEntity, slot: number, x: number, y: number, accepts: Item)
.add_image(x: number, y: number, u: number, v: number, width: number, height: number)
.add_item(item: Item, damage: number, x: number, y: number, tooltip: string)
.add_item_slot(key: string, slot: number, x: number, y: number)
.add_item_view(list: string, x: number, y: number, columns: number)
.add_liquid_gauge(saved_number: string, saved_liquid: string, x: number, y: number, height: number)
.add_overlay_rect(x: number, y: number, width: number, height: number, color: Color)
.add_player_inventory(main_x: number, main_y: number, hotbar_x: number, hotbar_y: number)
.add_press_area(name: string, x: number, y: number, width: number, height: number)
.add_press_grid(name: string, x: number, y: number, columns: number, rows: number)
.add_progress_bar(saved_number: string, x: number, y: number, width: number, height: number, u: number, v: number)
.add_rect(x: number, y: number, width: number, height: number, color: Color)
.add_scrollbar(name: string, x: number, y: number, height: number, last: number, value: number, step: number)
.add_search_field(name: string, text: string, x: number, y: number, width: number, height: number)
.add_slot(slot: number, x: number, y: number)
.add_slot_filter(slot: number, item: Item, max: number)
.add_stack_filter(item: Item)
.add_stack_slot(stack: ItemStack, key: string, record: number, x: number, y: number)
.add_text(text: string, x: number, y: number, color: Color)
.add_text_field(name: string, text: string, x: number, y: number, width: number, height: number)
.add_texture(texture_path: resource, x: number, y: number, u: number, v: number, width: number, height: number)
.add_ticker(name: string, ticks: number)
.add_top_button(name: string, text: string, x: number, y: number, width: number, height: number)
.add_trimmed_text(text: string, x: number, y: number, color: Color, width: number)
.open(player: Player, block_entity: BlockEntity)
.open_item(player: Player, stack: ItemStack)
.set_item_view_button(name: string)
.set_shift_click_button(name: string)
.set_size(width: number, height: number)
.set_slot_limit(slot: number, limit: number)
.set_terminal_size(width: number, base_height: number, reserved_space: number, max_rows: number)

## HarvestContext
.drop(stack: ItemStack)
.drop_experience(amount: number)
.fortune() number
.silk_touch() bool

## ItemEntity
.count() number
.damage() number
.discard()
.entity() Entity
.get_data() Store
.pickup_delay() number
.position() Vec3
.set_pickup_delay(ticks: number)
.set_stack(stack: ItemStack)
.set_unlimited_lifetime()
.stack() ItemStack

## ItemIconContext
.add_block_box(block: Item, damage: number, x1: number, y1: number, z1: number, x2: number, y2: number, z2: number)
.add_item_layer(item: Item, damage: number)
.add_layer(texture: resource, color: Color)
.is_shift_down() bool

## ItemInitContext
.add_listed_stack() Store
.set_attack_damage(damage: number)
.set_dispenser_use()
.set_durability(uses: number)
.set_max_stack(size: number)
.set_part_host(block: string)
.set_tool(tool_class: string, harvest_level: number, speed: number)

## ItemStack
.clear_custom_name()
.count() number
.damage() number
.get_burn_time() number
.get_custom_name() Option[string]
.get_data() Store
.item() Item
.matches(other: ItemStack) bool
.set_custom_name(name: string)
.wear(amount: number) bool
.with_count(count: number) ItemStack

## ItemTooltipContext
.add_line(text: string)
.append_name(text: string)
.get_item_name(item: Item, damage: number) string
.set_bar(fraction: number)

## ItemUseContext
.get_block_pos() Option[BlockPos]
.get_face() number
.get_level() Level
.get_store() Store
.is_sneaking() bool
.replace_held_item(item: Item)

## Level
.add_bolt(x1: number, y1: number, z1: number, x2: number, y2: number, z2: number, color: Color)
.add_glow_particle(texture: resource, x: number, y: number, z: number, velocity_x: number, velocity_y: number, velocity_z: number, color: Color, size: number, end_size: number, ticks: number)
.break_block(x: number, y: number, z: number)
.count_entities_in_chunk(x: number, z: number) number
.count_item_entities(x: number, y: number, z: number, radius: number) number
.count_item_entities_of(x: number, y: number, z: number, radius: number, item: Item) number
.count_mobs(category: string) number
.damage_entities(x: number, y: number, z: number, radius: number, amount: number)
.dimension() string
.explode(x: number, y: number, z: number, power: number)
.find_item_entity(x: number, y: number, z: number, radius: number) Option[ItemEntity]
.get_block(x: number, y: number, z: number) string
.get_block_drop(x: number, y: number, z: number) Option[BlockDrop]
.get_block_entity(x: number, y: number, z: number) Option[BlockEntity]
.get_block_hardness(x: number, y: number, z: number) number
.get_block_light(x: number, y: number, z: number) number
.get_block_metadata(x: number, y: number, z: number) number
.get_build_height() number
.get_explosion_resistance(x: number, y: number, z: number) number
.get_ground_level() number
.get_height(x: number, z: number) number
.get_hostile_block_light_limit() number
.get_item_entity(x: number, y: number, z: number, radius: number, index: number) Option[ItemEntity]
.get_light(x: number, y: number, z: number) number
.get_light_opacity(x: number, y: number, z: number) number
.get_liquid(x: number, y: number, z: number) Option[string]
.get_mob_cap(category: string) number
.get_player(name: string) Option[Player]
.get_redstone_output(x: number, y: number, z: number, face: number) number
.get_redstone_signal(x: number, y: number, z: number) number
.get_sky_light(x: number, y: number, z: number) number
.get_store() Store
.get_time() number
.has_mob_category(category: string) bool
.has_neighbor_signal(x: number, y: number, z: number) bool
.is_air(x: number, y: number, z: number) bool
.is_hostile_spawn_space(x: number, y: number, z: number) bool
.is_liquid_source(x: number, y: number, z: number) bool
.is_raining_at(x: number, y: number, z: number) bool
.is_side_solid(x: number, y: number, z: number, face: number) bool
.name() string
.place_block(x: number, y: number, z: number, block_name: string)
.place_item(x: number, y: number, z: number, face: number, stack: ItemStack) bool
.play_sound(x: number, y: number, z: number, sound: string, volume: number, pitch: number)
.prime_tnt(x: number, y: number, z: number, fuse: number)
.random_float() number
.random_gaussian() number
.random_int(bound: number) number
.set_block_metadata(x: number, y: number, z: number, value: number)
.set_time(ticks: number)
.swap_region(store: Store, size_x: number, size_y: number, size_z: number, x: number, y: number, z: number) bool

## LiquidResponse
.answer_amount(amount: number)
.answer_liquid(liquid: string)
.answer_none()

## ListRowResponse
.index() number
.set_text(text: string)
.set_text_colour(color: Color)
.widget() Widget

## Math
Math.abs(value: number) number
Math.atan2(y: number, x: number) number
Math.ceil(value: number) number
Math.cos(angle: number) number
Math.cosh(value: number) number
Math.floor(value: number) number
Math.max(a: number, b: number) number
Math.min(a: number, b: number) number
Math.pi() number
Math.pow(base: number, exponent: number) number
Math.remainder(value: number, divisor: number) number
Math.sign(value: number) number
Math.sin(angle: number) number
Math.sinh(value: number) number
Math.sqrt(value: number) number
Math.tau() number
Math.to_degrees(radians: number) number
Math.xor(a: number, b: number) number

## Option
.has() bool
.set(value: $Value)
.unwrap() $Value
Option.new() Option[$Value]

## OverlayClickContext
.button() number
.carried_item() Option[Item]
.close_screen()
.delete_carried_item()
.gui_height() number
.gui_left() number
.gui_top() number
.gui_width() number
.mouse_x() number
.mouse_y() number
.screen_height() number
.screen_width() number
.shift() bool
.take()

## OverlayHudContext
.add_text(text: string, x: number, y: number, color: Color)
.get_level() Level
.screen_height() number
.screen_width() number
.top_inset() number

## OverlayKeyContext
.character() number
.ctrl() bool
.key() number
.repeat() bool
.shift() bool
.take()

## OverlayRenderContext
.carried_item() Option[Item]
.draw_box(x1: number, y1: number, x2: number, y2: number)
.draw_fill(x1: number, y1: number, x2: number, y2: number, color: Color)
.draw_item(item: Item, count: number, x: number, y: number)
.draw_nine_slice(texture: resource, x: number, y: number, width: number, height: number, left: number, right: number, top: number, bottom: number)
.draw_text(text: string, x: number, y: number, color: Color)
.draw_texture(texture: resource, x: number, y: number, width: number, height: number)
.draw_tooltip(text: string, x: number, y: number)
.gui_height() number
.gui_left() number
.gui_top() number
.gui_width() number
.mouse_x() number
.mouse_y() number
.screen_height() number
.screen_serial() number
.screen_width() number
.text_width(text: string) number

## OverlayScrollContext
.delta() number
.gui_height() number
.gui_left() number
.gui_top() number
.gui_width() number
.mouse_x() number
.mouse_y() number
.screen_height() number
.screen_width() number
.take()

## OverlayWorldBindingContext
.get_config() Config
.id() string

## OverlayWorldContext
.camera_x() number
.camera_y() number
.camera_z() number
.draw_line(x1: number, y1: number, z1: number, x2: number, y2: number, z2: number, color: Color)
.draw_triangle(x1: number, y1: number, z1: number, x2: number, y2: number, z2: number, x3: number, y3: number, z3: number, color: Color)
.get_config() Config
.get_level() Level
.get_spawn_squares(radius: number) SpawnSquares
.partial_tick() number
.player_x() number
.player_y() number
.player_z() number
.report_number(name: string, value: number)
.screen_closed_missed() bool
.set_depth_test(enabled: bool)

## OverlayWorldKeyContext
.ctrl() bool
.key() number

## Player
.award_achievement(id: string)
.clear_cursor_stack()
.close_screen()
.get_cursor_stack() Option[ItemStack]
.get_held_item() Option[Item]
.get_held_slot() number
.get_held_stack() Option[ItemStack]
.get_inventory_stack(slot: number) Option[ItemStack]
.get_name() string
.give_stack(stack: ItemStack) number
.has_achievement(id: string) bool
.is_shift_down() bool
.pitch() number
.position() Vec3
.ray_trace(reach: number) Option[RayHit]
.send_message(text: string)
.set_cursor_stack(stack: ItemStack)
.set_inventory_stack(slot: number, stack: ItemStack)
.take_inventory_items(slot: number, count: number) number
.yaw() number

## PrimedBlock
.discard()
.position() Vec3
.spawn()

## Random
.next_double() number
.next_float() number
.next_int(bound: number) number
.next_int32() number
Random.new() Random
Random.new_seeded(seed: number) Random

## RayHit
.block_pos() Option[BlockPos]
.entity() Option[Entity]
.face() number
.position() Vec3

## RenderBoundsContext
.declare(x1: number, y1: number, z1: number, x2: number, y2: number, z2: number)

## RenderContext
.draw_block_box(block: Item, damage: number, x1: number, y1: number, z1: number, x2: number, y2: number, z2: number)
.draw_box(x1: number, y1: number, z1: number, x2: number, y2: number, z2: number)
.draw_decal(texture: resource, face: number, u: number, v: number, half: number, inset: number, color: Color, glowing: bool)
.draw_model(model: resource, x: number, y: number, z: number, dx: number, dy: number, dz: number)
.draw_oriented_model(model: resource, forward: number, up: number)
.get_viewer() Option[Player]
.set_full_bright(full: bool)
.set_model_texture(key: string, texture: resource)

## RenderFrameContext
.camera_yaw() number
.draw_box(texture: resource, x1: number, y1: number, z1: number, x2: number, y2: number, z2: number)
.draw_flat_item(item: Item, damage: number, face: number, u: number, v: number, size: number)
.draw_item(item: Item, damage: number, count: number, x: number, y: number, z: number)
.draw_liquid(liquid: string, x1: number, y1: number, z1: number, x2: number, y2: number, z2: number)
.draw_model(model: resource, x: number, y: number, z: number, dx: number, dy: number, dz: number)
.draw_oriented_model(model: resource, forward: number, up: number, spin: number)
.draw_text(text: string, face: number, u: number, v: number, height: number, color: Color)
.draw_turned_model(model: resource, x: number, y: number, z: number, dx: number, dy: number, dz: number)
.partial_tick() number

## Screen
.add_button(name: string, text: string, x: number, y: number, width: number, height: number) Widget
.add_checkbox(name: string, text: string, checked: bool, x: number, y: number, width: number, height: number) Widget
.add_list(name: string, x: number, y: number, width: number, height: number, row_height: number) Widget
.add_slider(name: string, text: string, min: number, max: number, value: number, x: number, y: number, width: number, height: number) Widget
.add_text_field(name: string, text: string, x: number, y: number, width: number, height: number) Widget
.close()
.open()
.open_over()
Screen.new() Screen

## ScreenInitContext
.screen_height() number
.screen_width() number

## ScreenWidgetContext
.widget() Widget

## Screenshot
.capture(x1: number, y1: number, x2: number, y2: number) Screenshot
.change_from(other: Screenshot) number
.differs_from(other: Screenshot, percent: number)
.equals(reference: resource, x1: number, y1: number, x2: number, y2: number)
.same_as(other: Screenshot) bool
.tolerance(percent: number) Screenshot

## ShapeContext
.add_collision_box(x1: number, y1: number, z1: number, x2: number, y2: number, z2: number)
.add_selection_box(x1: number, y1: number, z1: number, x2: number, y2: number, z2: number)

## SpawnSquares
.block_light(index: number) number
.count() number
.sky_light(index: number) number
.x(index: number) number
.y(index: number) number
.z(index: number) number

## Store
.get_list_item(key: string, index: number, field: string) Option[Item]
.get_list_number(key: string, index: number, field: string) number
.get_list_stack(key: string, index: number, field: string) Option[ItemStack]
.get_list_text(key: string, index: number, field: string) string
.get_number(key: string) number
.has(key: string) bool
.list_append(key: string) number
.list_remove(key: string, index: number)
.list_size(key: string) number
.remove(key: string)
.set_list_item(key: string, index: number, field: string, item: Item)
.set_list_number(key: string, index: number, field: string, value: number)
.set_list_stack(key: string, index: number, field: string, stack: ItemStack)
.set_list_text(key: string, index: number, field: string, text: string)
.set_number(key: string, value: number)
.sort_list(key: string, field: string, descending: bool)

## String
String.compare(text: string, other: string) number
String.concat(first: string, second: string) string
String.equals_ignore_case(text: string, other: string) bool
String.from_character(code: number) string
String.from_double(value: number) string
String.from_float(value: number) string
String.from_number(value: number) string
String.index_of(text: string, needle: string) number
String.length(text: string) number
String.lowercase(text: string) string
String.substring(text: string, start: number, end: number) string
String.to_float(text: string) Option[number]
String.to_integer(text: string) Option[number]
String.to_number(text: string) Option[number]
String.translate(key: string) string
String.translate_with(key: string, value: string) string
String.trim(text: string) string

## TestInitContext
.get_origin() Vec3
.set_max_ticks(ticks: number)
.stall(milliseconds: number)

## TestTickContext
.assert(condition: bool, message: string)
.attack_entity(player: Player, target: Entity)
.benchmark_size() number
.block_collision(level: Level, x: number, y: number, z: number, x1: number, y1: number, z1: number, x2: number, y2: number, z2: number) bool
.block_ray_trace(level: Level, x: number, y: number, z: number, start_x: number, start_y: number, start_z: number, end_x: number, end_y: number, end_z: number) bool
.block_selection(level: Level, x: number, y: number, z: number, point_x: number, point_y: number, point_z: number) bool
.break_block(level: Level, x: number, y: number, z: number)
.break_speed(level: Level, x: number, y: number, z: number, speed: number) number
.camera() Vec3
.chest_loot_max(chest: string, item: Item) number
.chest_loot_min(chest: string, item: Item) number
.chest_loot_weight(chest: string, item: Item) number
.clear_carried_item()
.clear_held_item(player: Player)
.clear_inventory()
.click_screen(x: number, y: number, button: number) bool
.client_block_entity_present(x: number, y: number, z: number) bool
.client_day_time() number
.client_packet_without_world() bool
.client_saved_number(block_entity: BlockEntity, name: string) number
.close_screen()
.count_inventory_item(player: Player, item: Item) number
.craft_item(player: Player, stack: ItemStack)
.current_tick() number
.declared_binding_key(mod: string, id: string) number
.dispense(level: Level, x: number, y: number, z: number, face: number)
.display_tick(level: Level, x: number, y: number, z: number, seed: number) number
.dropped_experience(x: number, y: number, z: number, radius: number) number
.elapsed_millis() number
.enchant_held_item(player: Player, enchantment: string, level: number)
.expect_error(message: string)
.find_mob(level: Level, x: number, y: number, z: number, radius: number) Option[Entity]
.force_gc()
.generate_chunk(chunk_x: number, chunk_z: number)
.get_carried_item() Option[Item]
.get_client_level() Level
.get_config() Config
.get_day_time(level: Level) number
.get_held_count(player: Player) number
.get_listed_stack(item: Item, index: number) Option[ItemStack]
.get_origin() Vec3
.get_player() Player
.get_player_dimension() string
.get_spawn_squares(radius: number) SpawnSquares
.get_store() Store
.gui_height() number
.gui_item_view_count(view: number, cell: number) number
.gui_item_view_item(view: number, cell: number) Option[Item]
.gui_left() number
.gui_terminal_rows() number
.gui_top() number
.gui_width() number
.healed_health() number
.heard_chat(text: string) number
.heard_sounds(sound: string) number
.held_ender_teleports() number
.high_block_round_trip() number
.hot_reload_count(relative_path: string) number
.is_on_fire(target: Entity) bool
.item_bar(stack: ItemStack) number
.item_entity_position(item_entity: ItemEntity) Vec3
.item_icon(stack: ItemStack) string
.item_name_suffix(stack: ItemStack) string
.item_tooltip(stack: ItemStack) string
.light_applied(x: number, y: number, z: number) bool
.list_row_error() string
.load_nbt(block_entity: BlockEntity)
.mine_block(level: Level, x: number, y: number, z: number)
.mining_crack(level: Level, x: number, y: number, z: number) bool
.normalization_forced() bool
.not_done()
.notify_neighbors(level: Level, x: number, y: number, z: number)
.open_inventory(player: Player)
.overlay_drawn() bool
.overlay_first_frame_cleared() bool
.particle_position(index: number) Vec3
.pick_up_item(player: Player, stack: ItemStack)
.place_temporary_block(x: number, y: number, z: number, block_name: string)
.press_game_key(key: number)
.press_screen_key(key: number, ctrl: bool, shift: bool, release: bool) bool
.press_screen_key_altgr(key: number) bool
.press_world_key(key: number, ctrl: bool)
.press_world_key_id(id: string)
.primed_block_count(level: Level, block_name: string, x: number, y: number, z: number, radius: number) number
.rebuild_screen()
.release_screen(x: number, y: number, button: number)
.reload_count(relative_path: string) number
.remove_entities(level: Level, kind: string)
.reported_number(name: string) number
.reset_host_call_counts()
.round_trip_nbt(block_entity: BlockEntity)
.rows_asked() number
.screen_height() number
.screen_open() bool
.screen_width() number
.screenshot() Screenshot
.scroll_screen(x: number, y: number, delta: number) bool
.set_block_entity_unloaded(level: Level, x: number, y: number, z: number, unloaded: bool)
.set_box_radius(radius: number)
.set_carried_item(item: Item)
.set_custom_name(block_entity: BlockEntity, name: string)
.set_daylight_cycle(level: Level, on: bool) bool
.set_dimension(dimension: string) bool
.set_gui_scale(scale: number)
.set_held_item(player: Player, item: Item)
.set_mod_file_state(relative_path: string, state: string)
.set_mouse_position(x: number, y: number)
.set_nbt_item(block_entity: BlockEntity, path: string, item: Item)
.set_nbt_number(block_entity: BlockEntity, path: string, type: string, value: number)
.set_player_position(x: number, y: number, z: number)
.set_player_rotation(yaw: number, pitch: number)
.set_raining(level: Level, raining: bool)
.set_shift_down(shift: bool)
.set_sneaking(player: Player, sneaking: bool)
.sheep_color(target: Entity) number
.shoot_arrow(level: Level, x: number, y: number, z: number, burning: bool)
.spawn_mob(level: Level, id: string, x: number, y: number, z: number)
.spawn_world_mob(level: Level, id: string, x: number, y: number, z: number)
.stall(milliseconds: number)
.tick_block_entity(block_entity: BlockEntity, ticks: number)
.tick_level(level: Level, ticks: number) number
.use_block(level: Level, x: number, y: number, z: number)
.use_block_face(level: Level, x: number, y: number, z: number, face: number)
.use_held_item(player: Player)
.villager_trade_buy(profession: number, index: number) ItemStack
.villager_trade_count(profession: number) number
.villager_trade_sell(profession: number, index: number) ItemStack
.world_overlay_drawn() bool
.world_settled() bool

## Vec3
.x() number
.y() number
.z() number
Vec3.new(x: number, y: number, z: number) Vec3
Vec3.zero() Vec3

## VillagerTradeContext
.add_trade(buy: ItemStack, sell: ItemStack)
.random_float() number
.random_int(bound: number) number

## Widget
.checked() bool
.select(index: number)
.selected() number
.set_active(active: bool)
.set_checked(checked: bool)
.set_position(x: number, y: number)
.set_rows(count: number)
.set_text(text: string)
.set_text_colour(color: Color)
.set_value(value: number)
.set_visible(visible: bool)
.text() string
.value() number

# Host functions

add_category_recipe(category: number) number
add_recipe_category(kind: string, name: string) number
add_smelting_recipe(input: Item, input_damage: number, output: ItemStack, experience: number)
container_transfer(category: number, recipe: number, max: bool) bool
container_transfer_state(category: number, recipe: number) number
declare_liquid(name: string)
drop_inventory(level: Level, x: number, y: number, z: number)
equals(a: $Type, b: $Type) bool
find_item(resource_location: ResourceLocation) Option[Item]
give_item(item: Item)
give_item_stack(item: Item)
gui(texture_path: resource) GUI
has_sound(sound: string) bool
is_operator() bool
is_plain_opaque_block(item: Item) bool
item(resource_location: ResourceLocation) Item
item_at(index: number) Item
item_block(item: Item, damage: number) string
item_burn_time(item: Item, damage: number) number
item_container_item(item: Item) Option[Item]
item_count() number
item_entity(level: Level, x: number, y: number, z: number, item_stack: ItemStack) ItemEntity
item_list_index(item: Item) number
item_max_damage(item: Item) number
item_max_stack(item: Item) number
item_mod_name(item: Item) string
item_name(item: Item) string
item_smelt_result(item: Item, damage: number) Option[ItemStack]
item_stack(item: Item, damage: number, count: number) ItemStack
item_tooltip(item: Item) string
ore_matches(item: Item, damage: number, other: Item, other_damage: number) bool
play_ui_sound(sound: string, volume: number, pitch: number)
primed_block(level: Level, block_name: string, x: number, y: number, z: number, fuse: number) PrimedBlock
print(value: $Value)
print2(a: $Value1, b: $Value2)
print3(a: $Value1, b: $Value2, c: $Value3)
recipe_catalyst_count(category: number) number
recipe_catalyst_item(category: number, index: number) Item
recipe_category_count() number
recipe_category_kind(category: number) string
recipe_category_name(category: number) string
recipe_category_reference(category: number) string
recipe_count(category: number) number
recipe_count_for(category: number, item: Item, uses: bool) number
recipe_index_for(category: number, item: Item, index: number, uses: bool) number
recipe_slot_amount(category: number, recipe: number, slot: number) number
recipe_slot_count(category: number, recipe: number) number
recipe_slot_item(category: number, recipe: number, slot: number, alternative: number) Item
recipe_slot_item_count(category: number, recipe: number, slot: number) number
recipe_text(category: number, recipe: number) string
recipe_value(category: number, recipe: number, name: string) number
register_achievement(id: string, icon: ItemStack, column: number, row: number, parent: string)
resource_location(resource_location_string: string) ResourceLocation
screen_click_area(x: number, y: number) string
search_item_at(text: string, index: number) Item
search_item_count(text: string) number
set_category_recipe_slot(category: number, recipe: number, slot: number, stack: ItemStack)
set_category_recipe_text(category: number, recipe: number, text: string)
set_operator(operator: bool)
