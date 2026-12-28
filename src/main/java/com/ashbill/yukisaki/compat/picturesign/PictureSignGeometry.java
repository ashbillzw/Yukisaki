package com.ashbill.yukisaki.compat.picturesign;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/** A snapshot of both faces. Keep corners relative to the sign so world coordinates stay double precision. */
public final class PictureSignGeometry {
    public interface Source {
        PictureSignGeometry yukisaki$pictureGeometry();
    }

    private static final Pattern DIMENSIONS = Pattern.compile("(.*\\d:.*\\d:.*\\d:.*\\d:.*\\d)");
    private static final Binding API = Binding.load();

    private final BlockState state;
    private final SignText front;
    private final SignText back;
    final Vector3f[] corners;
    private final AABB bounds;

    public PictureSignGeometry(SignBlockEntity sign) {
        state = sign.getBlockState();
        front = sign.getFrontText();
        back = sign.getBackText();
        List<Vector3f> points = new ArrayList<>();
        if (API != null) {
            addFace(sign, true, front, points);
            addFace(sign, false, back, points);
        }
        corners = points.toArray(Vector3f[]::new);
        if (corners.length == 0) {
            bounds = null;
            return;
        }
        Vector3f min = new Vector3f(corners[0]), max = new Vector3f(min);
        for (Vector3f point : corners) {
            min.min(point);
            max.max(point);
        }
        bounds = new AABB(min.x, min.y, min.z, max.x, max.y, max.z).inflate(0.001).move(sign.getBlockPos());
    }

    public boolean matches(SignBlockEntity sign) {
        return state == sign.getBlockState() && front == sign.getFrontText() && back == sign.getBackText();
    }

    public boolean visible() {
        if (bounds == null) return false;
        try {
            return API.enabled.getBoolean(null);
        } catch (IllegalAccessException ignored) {
            return false;
        }
    }

    public AABB includeIn(AABB original) {
        return original.minmax(bounds);
    }

    // PictureSign is an optional Fabric mod loaded via Connector. Its two geometry helpers
    // are private. Bind once, without loading any media or duplicating its wall/hanging sign rules.
    private record Binding(Field enabled, Method type, Method dimensions, Method offset) {
        static Binding load() {
            try {
                String root = "eu.midnightdust.picturesign.";
                Class<?> types = Class.forName(root + "util.PictureSignType");
                Class<?> renderer = Class.forName(root + "render.PictureSignRenderer");
                Method dimensions = renderer.getDeclaredMethod("getDimensions", String.class, String.class);
                Method offset = renderer.getDeclaredMethod("getOffset", BlockEntity.class, boolean.class, types);
                dimensions.setAccessible(true);
                offset.setAccessible(true);
                return new Binding(Class.forName(root + "config.PictureSignConfig").getField("enabled"),
                        types.getMethod("getType", SignBlockEntity.class, boolean.class), dimensions, offset);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LogUtils.getLogger().warn("PictureSign geometry unavailable, keeping original culling bounds", e);
                return null;
            }
        }
    }

    private static float number(Object record, String component) throws ReflectiveOperationException {
        return (float) record.getClass().getMethod(component).invoke(record);
    }

    private static void addFace(SignBlockEntity sign, boolean front, SignText text, List<Vector3f> points) {
        if (!text.getMessage(0, false).getString().startsWith("!")) return;
        String size = text.getMessage(3, false).getString();
        if (!DIMENSIONS.matcher(size).matches()) return;
        try {
            Enum<?> type = (Enum<?>) API.type.invoke(null, sign, front);
            if (type.name().equals("NONE")) return;
            Object offset = API.offset.invoke(null, sign, front, type);
            if (offset == null) return; // Audio or an unsupported mounting.
            Object d = API.dimensions.invoke(null, text.getMessage(2, false).getString(), size);
            float width = number(d, "width"), height = number(d, "height");
            if (width == 0 || height == 0) return;

            // PictureRenderer renders from (0, 0, 1), not around the centre of the quad.
            PoseStack pose = new PoseStack();
            pose.translate(number(offset, "xOffset") + number(d, "x"), number(d, "y"),
                    number(offset, "zOffset") + number(d, "z"));
            pose.mulPose(Axis.YP.rotationDegrees(number(offset, "yRotation") + number(d, "yRot")));
            pose.mulPose(Axis.XP.rotationDegrees(number(d, "xRot")));
            pose.mulPose(Axis.ZP.rotationDegrees(number(d, "zRot")));
            Vector3f[] face = {new Vector3f(0, 0, 1), new Vector3f(width, 0, 1),
                    new Vector3f(width, height, 1), new Vector3f(0, height, 1)};
            for (Vector3f point : face) {
                pose.last().pose().transformPosition(point);
                if (!point.isFinite()) return;
            }
            Collections.addAll(points, face);
        } catch (ReflectiveOperationException ignored) {
            // A malformed face must not suppress the opposite face or the original sign.
        }
    }
}
