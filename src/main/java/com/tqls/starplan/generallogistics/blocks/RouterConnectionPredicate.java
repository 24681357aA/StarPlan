package com.tqls.starplan.generallogistics.blocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public class RouterConnectionPredicate {
    public static final RouterConnectionPredicate INSTANCE = new RouterConnectionPredicate();

    private RouterConnectionPredicate() {
    }

    public boolean shouldConnect(BlockGetter level, BlockPos pos, Direction facing, BlockState self, BlockState other, BlockState stateInFront, int direction) {
        if (direction != 1 && direction != 2 && direction != 4 && direction != 8) {
            Block block = self.getBlock();
            if (block instanceof RouterBaseBlock) {
                RouterBaseBlock router = (RouterBaseBlock) block;
                Direction side = worldDirection(facing, direction);
                if (router.isBlocked(self, side)) {
                    return false;
                } else {
                    Block block1 = other.getBlock();
                    if (block1 instanceof RouterBaseBlock) {
                        RouterBaseBlock otherRouter = (RouterBaseBlock) block1;
                        return !otherRouter.isBlocked(other, side.getOpposite());
                    } else {
                        return false;
                    }
                }
            } else {
                return false;
            }
        } else {
            return false;
        }
    }

    private static Direction worldDirection(Direction facing, int direction) {
        int[] up = upVector(facing);
        int[] right = rightVector(facing);
        int x;
        int y;
        int z;
        switch (direction) {
            case 16: // TOP
                x = up[0];
                y = up[1];
                z = up[2];
                break;
            case 2: // TOP_RIGHT
                x = up[0] + right[0];
                y = up[1] + right[1];
                z = up[2] + right[2];
                break;
            case 4: // RIGHT
                x = right[0];
                y = right[1];
                z = right[2];
                break;
            case 8: // BOTTOM_RIGHT
                x = -up[0] + right[0];
                y = -up[1] + right[1];
                z = -up[2] + right[2];
                break;
            case 32: // BOTTOM
                x = -up[0];
                y = -up[1];
                z = -up[2];
                break;
            case 64: // BOTTOM_LEFT
                x = -up[0] - right[0];
                y = -up[1] - right[1];
                z = -up[2] - right[2];
                break;
            case 128: // LEFT
                x = -right[0];
                y = -right[1];
                z = -right[2];
                break;
            case 256: // TOP_LEFT
            default:
                x = up[0] - right[0];
                y = up[1] - right[1];
                z = up[2] - right[2];
        }
        return directionFromOffset(x, y, z);
    }

    private static Direction directionFromOffset(int x, int y, int z) {
        if (x == 1 && y == 0 && z == 0) {
            return Direction.EAST;
        } else if (x == -1 && y == 0 && z == 0) {
            return Direction.WEST;
        } else if (x == 0 && y == 1 && z == 0) {
            return Direction.UP;
        } else if (x == 0 && y == -1 && z == 0) {
            return Direction.DOWN;
        } else if (x == 0 && y == 0 && z == 1) {
            return Direction.SOUTH;
        } else {
            return x == 0 && y == 0 && z == -1 ? Direction.NORTH : Direction.UP;
        }
    }

    private static int[] upVector(Direction facing) {
        switch (facing) {
            case DOWN:
                return new int[]{0, 0, 1};
            case UP:
                return new int[]{0, 0, -1};
            case NORTH:
            case SOUTH:
            case WEST:
            case EAST:
            default:
                return new int[]{0, 1, 0};
        }
    }

    private static int[] rightVector(Direction facing) {
        switch (facing) {
            case DOWN:
            case UP:
                return new int[]{1, 0, 0};
            case NORTH:
                return new int[]{-1, 0, 0};
            case SOUTH:
                return new int[]{1, 0, 0};
            case WEST:
                return new int[]{0, 0, 1};
            case EAST:
            default:
                return new int[]{0, 0, -1};
        }
    }
}
