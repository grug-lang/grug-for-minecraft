# The smoketest host (#1585). GRUG_RS is a grug-rs checkout at core/build.gradle.kts's
# grugRsRevision with `cargo build --release -p gruggers` run in it.
GRUG_RS ?= $(HOME)/agent-workspaces/grug-rs-1585
CC ?= gcc
CFLAGS ?= -O2 -g -Wall -Wextra -Wpedantic -Werror -std=gnu11
SAN ?=
OUT ?= smoketest
SELFTEST ?= selftest
ROOT := $(abspath $(CURDIR)/../..)

GEN := api_table.inc recipes.inc mod_config.inc
SRC := $(wildcard src/*.c)
LIB := $(GRUG_RS)/target/release/libgruggers.a
# Objects live beside each binary, so builds with different OUT (and flags) never share one.
OBJ := $(SRC:src/%.c=$(OUT).obj/%.o)
SELFOBJ := $(SRC:src/%.c=$(SELFTEST).obj/%.o) $(SELFTEST).obj/selftest.o

$(OUT): $(OBJ) $(LIB)
	$(CC) $(CFLAGS) $(SAN) -o $@ $(OBJ) $(LIB) -lm -lpthread -ldl

# The generated includes only need to exist before the first compile; after it, the dependency files
# name what each object really reads.
$(OUT).obj/%.o: src/%.c | $(GEN)
	@mkdir -p $(@D)
	$(CC) $(CFLAGS) $(SAN) -I. -MMD -MP -c -o $@ $<

api_table.inc: gen_api_table.py $(ROOT)/mod_api.json
	python3 gen_api_table.py $(ROOT)/mod_api.json $@

# The mods' crafting recipes, which update_recipe_output matches a grid against.
recipes.inc: gen_recipes.py $(shell find $(ROOT)/mods -path '*/data/*/recipes/*' -name '*.json')
	python3 gen_recipes.py $(ROOT)/mods $@

# One row per option and per key binding a mod's about.json declares, which the host owns and the
# smoketest serves as the declared default.
mod_config.inc: gen_config.py $(shell find $(ROOT)/mods -name about.json)
	python3 gen_config.py $(ROOT)/mods $@

# C tests of the pure helpers (selftest.c), a separate binary that never feeds the coverage run. It
# links the host's own objects, with the host's main renamed out of the way.
$(SELFTEST): $(SELFOBJ) $(LIB)
	$(CC) $(CFLAGS) $(SAN) -o $@ $(SELFOBJ) $(LIB) -lm -lpthread -ldl

$(SELFTEST).obj/%.o: src/%.c | $(GEN)
	@mkdir -p $(@D)
	$(CC) $(CFLAGS) $(SAN) -I. -Dmain=smoketest_main -MMD -MP -c -o $@ $<

$(SELFTEST).obj/selftest.o: selftest.c | $(GEN)
	@mkdir -p $(@D)
	$(CC) $(CFLAGS) $(SAN) -I. -MMD -MP -c -o $@ $<

-include $(OBJ:.o=.d) $(SELFOBJ:.o=.d)

clean:
	rm -rf smoketest selftest smoketest.obj selftest.obj api_table.inc recipes.inc mod_config.inc
