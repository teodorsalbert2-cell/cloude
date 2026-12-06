import java.io.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Generuje dane bloków/przedmiotów/bytów 1.21.4 dla TBoty (uruchamiane raz, wynik w resources). */
public class GenData {
    public static void main(String[] a) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(a[0])))) {
            out.writeInt(0x54424431); // "TBD1"
            // --- bloki ---
            Map<String, Integer> shapeIdx = new LinkedHashMap<>();
            List<List<AABB>> shapes = new ArrayList<>();
            int n = Block.BLOCK_STATE_REGISTRY.size();
            int[] shapeOf = new int[n];
            for (int id = 0; id < n; id++) {
                BlockState s = Block.BLOCK_STATE_REGISTRY.byId(id);
                VoxelShape v = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                List<AABB> boxes = v.isEmpty() ? List.of() : v.toAabbs();
                String key = boxes.toString();
                Integer i = shapeIdx.get(key);
                if (i == null) { i = shapes.size(); shapeIdx.put(key, i); shapes.add(boxes); }
                shapeOf[id] = i;
            }
            out.writeInt(shapes.size());
            for (List<AABB> l : shapes) {
                out.writeByte(l.size());
                for (AABB b : l) { out.writeDouble(b.minX); out.writeDouble(b.minY); out.writeDouble(b.minZ); out.writeDouble(b.maxX); out.writeDouble(b.maxY); out.writeDouble(b.maxZ); }
            }
            List<String> blockNames = new ArrayList<>();
            for (Block b : BuiltInRegistries.BLOCK) blockNames.add(BuiltInRegistries.BLOCK.getKey(b).getPath());
            out.writeInt(blockNames.size());
            for (String s : blockNames) out.writeUTF(s);
            out.writeInt(n);
            for (int id = 0; id < n; id++) {
                BlockState s = Block.BLOCK_STATE_REGISTRY.byId(id);
                Block b = s.getBlock();
                int flags = 0;
                if (s.isAir()) flags |= 1;
                if (s.hasLargeCollisionShape()) flags |= 2;
                if (s.is(Blocks.MOVING_PISTON)) flags |= 4;
                boolean bad = s.is(Blocks.FIRE) || s.is(Blocks.SOUL_FIRE) || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.CACTUS)
                        || s.is(Blocks.CAMPFIRE) || s.is(Blocks.SOUL_CAMPFIRE) || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.POWDER_SNOW)
                        || s.is(Blocks.WITHER_ROSE) || s.is(Blocks.COBWEB) || s.is(Blocks.NETHER_PORTAL) || s.is(Blocks.END_PORTAL)
                        || s.is(Blocks.END_GATEWAY) || s.is(Blocks.POINTED_DRIPSTONE) || s.is(BlockTags.FIRE);
                if (bad) flags |= 8;
                if (s.is(BlockTags.CLIMBABLE) || b instanceof LadderBlock || b instanceof VineBlock || b instanceof ScaffoldingBlock) flags |= 16;
                if (s.is(Blocks.LADDER)) flags |= 32;
                if (b instanceof TrapDoorBlock && s.getValue(TrapDoorBlock.OPEN)) flags |= 64;
                if (s.is(Blocks.COBWEB)) flags |= 128;
                if (s.is(Blocks.SWEET_BERRY_BUSH)) flags |= 256;
                if (s.is(Blocks.WATER)) flags |= 512;
                if (s.is(Blocks.BUBBLE_COLUMN)) flags |= 1024;
                if (b instanceof SignBlock) flags |= 2048;
                int facing = -1;
                if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) facing = s.getValue(BlockStateProperties.HORIZONTAL_FACING).get3DDataValue();
                FluidState f = s.getFluidState();
                int fluid = f.isEmpty() ? 0 : (f.getType().isSame(Fluids.WATER) ? 1 : 2);
                out.writeShort(BuiltInRegistries.BLOCK.getId(b));
                out.writeShort(shapeOf[id]);
                out.writeShort(flags);
                out.writeByte(facing);
                out.writeByte(fluid);
                out.writeFloat(f.isEmpty() ? 0f : f.getOwnHeight());
                out.writeFloat(b.getFriction());
                out.writeFloat(b.getSpeedFactor());
                out.writeFloat(b.getJumpFactor());
            }
            // --- przedmioty ---
            out.writeInt(BuiltInRegistries.ITEM.size());
            for (var it : BuiltInRegistries.ITEM) out.writeUTF(BuiltInRegistries.ITEM.getKey(it).getPath());
            // --- byty ---
            out.writeInt(BuiltInRegistries.ENTITY_TYPE.size());
            for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
                out.writeUTF(BuiltInRegistries.ENTITY_TYPE.getKey(t).getPath());
                out.writeFloat(t.getWidth());
                out.writeFloat(t.getHeight());
                @SuppressWarnings("unchecked")
                boolean living = DefaultAttributes.hasSupplier((EntityType<? extends net.minecraft.world.entity.LivingEntity>) (EntityType) t);
                out.writeBoolean(living);
            }
            System.out.println("states=" + n + " shapes=" + shapes.size() + " items=" + BuiltInRegistries.ITEM.size() + " entities=" + BuiltInRegistries.ENTITY_TYPE.size());
        }
    }
}
