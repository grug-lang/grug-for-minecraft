package net.minecraft.block;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

class RailBlock$RailNode {
    private World world;
    private int x;
    private int y;
    private int z;
    private int metadata;
    private List connections;

    public RailBlock$RailNode(RailBlock railBlock, World world, int x, int y, int z) {
        this.f_43951729 = railBlock;
        this.connections = new ArrayList();
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.metadata = world.getBlockMetadata(x, y, z);
        this.updateConnections();
    }

    private void updateConnections() {
        this.connections.clear();
        if (this.metadata == 0) {
            this.connections.add(new BlockPos(this.x, this.y, this.z - 1));
            this.connections.add(new BlockPos(this.x, this.y, this.z + 1));
        } else if (this.metadata == 1) {
            this.connections.add(new BlockPos(this.x - 1, this.y, this.z));
            this.connections.add(new BlockPos(this.x + 1, this.y, this.z));
        } else if (this.metadata == 2) {
            this.connections.add(new BlockPos(this.x - 1, this.y, this.z));
            this.connections.add(new BlockPos(this.x + 1, this.y + 1, this.z));
        } else if (this.metadata == 3) {
            this.connections.add(new BlockPos(this.x - 1, this.y + 1, this.z));
            this.connections.add(new BlockPos(this.x + 1, this.y, this.z));
        } else if (this.metadata == 4) {
            this.connections.add(new BlockPos(this.x, this.y + 1, this.z - 1));
            this.connections.add(new BlockPos(this.x, this.y, this.z + 1));
        } else if (this.metadata == 5) {
            this.connections.add(new BlockPos(this.x, this.y, this.z - 1));
            this.connections.add(new BlockPos(this.x, this.y + 1, this.z + 1));
        } else if (this.metadata == 6) {
            this.connections.add(new BlockPos(this.x + 1, this.y, this.z));
            this.connections.add(new BlockPos(this.x, this.y, this.z + 1));
        } else if (this.metadata == 7) {
            this.connections.add(new BlockPos(this.x - 1, this.y, this.z));
            this.connections.add(new BlockPos(this.x, this.y, this.z + 1));
        } else if (this.metadata == 8) {
            this.connections.add(new BlockPos(this.x - 1, this.y, this.z));
            this.connections.add(new BlockPos(this.x, this.y, this.z - 1));
        } else if (this.metadata == 9) {
            this.connections.add(new BlockPos(this.x + 1, this.y, this.z));
            this.connections.add(new BlockPos(this.x, this.y, this.z - 1));
        }
    }

    private void removeSoftConnections() {
        for (int var1 = 0; var1 < this.connections.size(); var1++) {
            RailBlock$RailNode var2 = this.getNeighborRail((BlockPos) this.connections.get(var1));
            if (var2 != null && var2.connectsTo(this)) {
                this.connections.set(var1, new BlockPos(var2.x, var2.y, var2.z));
            } else {
                this.connections.remove(var1--);
            }
        }
    }

    private boolean couldConnectTo(int x, int y, int z) {
        if (this.world.getBlock(x, y, z) == this.f_43951729.id) {
            return true;
        } else {
            return this.world.getBlock(x, y + 1, z) == this.f_43951729.id
                    ? true
                    : this.world.getBlock(x, y - 1, z) == this.f_43951729.id;
        }
    }

    private RailBlock$RailNode getNeighborRail(BlockPos pos) {
        if (this.world.getBlock(pos.x, pos.y, pos.z) == this.f_43951729.id) {
            return new RailBlock$RailNode(this.f_43951729, this.world, pos.x, pos.y, pos.z);
        } else if (this.world.getBlock(pos.x, pos.y + 1, pos.z) == this.f_43951729.id) {
            return new RailBlock$RailNode(this.f_43951729, this.world, pos.x, pos.y + 1, pos.z);
        } else {
            return this.world.getBlock(pos.x, pos.y - 1, pos.z) == this.f_43951729.id
                    ? new RailBlock$RailNode(this.f_43951729, this.world, pos.x, pos.y - 1, pos.z)
                    : null;
        }
    }

    private boolean connectsTo(RailBlock$RailNode rail) {
        for (int var2 = 0; var2 < this.connections.size(); var2++) {
            BlockPos var3 = (BlockPos) this.connections.get(var2);
            if (var3.x == rail.x && var3.z == rail.z) {
                return true;
            }
        }

        return false;
    }

    private boolean hasConnection(int x, int y, int z) {
        for (int var4 = 0; var4 < this.connections.size(); var4++) {
            BlockPos var5 = (BlockPos) this.connections.get(var4);
            if (var5.x == x && var5.z == z) {
                return true;
            }
        }

        return false;
    }

    private int countConnections() {
        int var1 = 0;
        if (this.couldConnectTo(this.x, this.y, this.z - 1)) {
            var1++;
        }

        if (this.couldConnectTo(this.x, this.y, this.z + 1)) {
            var1++;
        }

        if (this.couldConnectTo(this.x - 1, this.y, this.z)) {
            var1++;
        }

        if (this.couldConnectTo(this.x + 1, this.y, this.z)) {
            var1++;
        }

        return var1;
    }

    private boolean canConnectTo(RailBlock$RailNode rail) {
        if (this.connectsTo(rail)) {
            return true;
        } else if (this.connections.size() == 2) {
            return false;
        } else if (this.connections.size() == 0) {
            return true;
        } else {
            BlockPos var2 = (BlockPos) this.connections.get(0);
            return rail.y == this.y && var2.y == this.y ? true : true;
        }
    }

    private void addConnection(RailBlock$RailNode rail) {
        this.connections.add(new BlockPos(rail.x, rail.y, rail.z));
        boolean var2 = this.hasConnection(this.x, this.y, this.z - 1);
        boolean var3 = this.hasConnection(this.x, this.y, this.z + 1);
        boolean var4 = this.hasConnection(this.x - 1, this.y, this.z);
        boolean var5 = this.hasConnection(this.x + 1, this.y, this.z);
        byte var6 = -1;
        if (var2 || var3) {
            var6 = 0;
        }

        if (var4 || var5) {
            var6 = 1;
        }

        if (var3 && var5 && !var2 && !var4) {
            var6 = 6;
        }

        if (var3 && var4 && !var2 && !var5) {
            var6 = 7;
        }

        if (var2 && var4 && !var3 && !var5) {
            var6 = 8;
        }

        if (var2 && var5 && !var3 && !var4) {
            var6 = 9;
        }

        if (var6 == 0) {
            if (this.world.getBlock(this.x, this.y + 1, this.z - 1) == this.f_43951729.id) {
                var6 = 4;
            }

            if (this.world.getBlock(this.x, this.y + 1, this.z + 1) == this.f_43951729.id) {
                var6 = 5;
            }
        }

        if (var6 == 1) {
            if (this.world.getBlock(this.x + 1, this.y + 1, this.z) == this.f_43951729.id) {
                var6 = 2;
            }

            if (this.world.getBlock(this.x - 1, this.y + 1, this.z) == this.f_43951729.id) {
                var6 = 3;
            }
        }

        if (var6 < 0) {
            var6 = 0;
        }

        this.world.setBlockMetadata(this.x, this.y, this.z, var6);
    }

    private boolean hasNeighborRail(int x, int y, int z) {
        RailBlock$RailNode var4 = this.getNeighborRail(new BlockPos(x, y, z));
        if (var4 == null) {
            return false;
        } else {
            var4.removeSoftConnections();
            return var4.canConnectTo(this);
        }
    }

    public void updateState(boolean powered) {
        boolean var2 = this.hasNeighborRail(this.x, this.y, this.z - 1);
        boolean var3 = this.hasNeighborRail(this.x, this.y, this.z + 1);
        boolean var4 = this.hasNeighborRail(this.x - 1, this.y, this.z);
        boolean var5 = this.hasNeighborRail(this.x + 1, this.y, this.z);
        byte var6 = -1;
        if ((var2 || var3) && !var4 && !var5) {
            var6 = 0;
        }

        if ((var4 || var5) && !var2 && !var3) {
            var6 = 1;
        }

        if (var3 && var5 && !var2 && !var4) {
            var6 = 6;
        }

        if (var3 && var4 && !var2 && !var5) {
            var6 = 7;
        }

        if (var2 && var4 && !var3 && !var5) {
            var6 = 8;
        }

        if (var2 && var5 && !var3 && !var4) {
            var6 = 9;
        }

        if (var6 == -1) {
            if (var2 || var3) {
                var6 = 0;
            }

            if (var4 || var5) {
                var6 = 1;
            }

            if (powered) {
                if (var3 && var5) {
                    var6 = 6;
                }

                if (var4 && var3) {
                    var6 = 7;
                }

                if (var5 && var2) {
                    var6 = 9;
                }

                if (var2 && var4) {
                    var6 = 8;
                }
            } else {
                if (var2 && var4) {
                    var6 = 8;
                }

                if (var5 && var2) {
                    var6 = 9;
                }

                if (var4 && var3) {
                    var6 = 7;
                }

                if (var3 && var5) {
                    var6 = 6;
                }
            }
        }

        if (var6 == 0) {
            if (this.world.getBlock(this.x, this.y + 1, this.z - 1) == this.f_43951729.id) {
                var6 = 4;
            }

            if (this.world.getBlock(this.x, this.y + 1, this.z + 1) == this.f_43951729.id) {
                var6 = 5;
            }
        }

        if (var6 == 1) {
            if (this.world.getBlock(this.x + 1, this.y + 1, this.z) == this.f_43951729.id) {
                var6 = 2;
            }

            if (this.world.getBlock(this.x - 1, this.y + 1, this.z) == this.f_43951729.id) {
                var6 = 3;
            }
        }

        if (var6 < 0) {
            var6 = 0;
        }

        this.metadata = var6;
        this.updateConnections();
        this.world.setBlockMetadata(this.x, this.y, this.z, var6);

        for (int var7 = 0; var7 < this.connections.size(); var7++) {
            RailBlock$RailNode var8 = this.getNeighborRail((BlockPos) this.connections.get(var7));
            if (var8 != null) {
                var8.removeSoftConnections();
                if (var8.canConnectTo(this)) {
                    var8.addConnection(this);
                }
            }
        }
    }
}
