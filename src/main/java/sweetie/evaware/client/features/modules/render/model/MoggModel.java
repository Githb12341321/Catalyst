package sweetie.evaware.client.features.modules.render.model;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** A separate mesh: raised white letters on a black, solid plaque. Local +Z is its front. */
public final class MoggModel {
    private static final RenderLayer LAYER = RenderLayer.of("mogg_model", RenderSetup.builder(
            RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                    .withLocation(Identifier.of("catalyst", "pipeline/mogg_model"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false).withCull(true).withBlend(BlendFunction.TRANSLUCENT).build()))
            .translucent().build());
    private static final List<Vertex> MESH = buildMesh();

    private MoggModel() {}

    public static void submit(MatrixStack matrices, OrderedRenderCommandQueue queue, float opacity) {
        int alpha = Math.round(Math.clamp(opacity, 0f, 1f) * 255f) << 24;
        queue.submitCustom(matrices, LAYER, (entry, consumer) -> {
            Matrix4f transform = entry.getPositionMatrix();
            for (Vertex vertex : MESH) {
                consumer.vertex(transform, vertex.x, vertex.y, vertex.z).color(alpha | vertex.rgb);
            }
        });
    }

    private static List<Vertex> buildMesh() {
        List<Vertex> mesh = new ArrayList<>();
        box(mesh, -.5f, -.19f, -.045f, .5f, .19f, 0, 0x080808);
        String[][] glyphs = {
                {"10001", "11011", "10101", "10101", "10001", "10001", "10001"},
                {"01110", "11011", "10001", "10001", "10001", "11011", "01110"},
                {"01111", "11000", "10000", "10111", "10001", "11001", "01111"},
                {"01111", "11000", "10000", "10111", "10001", "11001", "01111"}
        };
        float cell = .036f;
        float left = -(23 * cell) / 2;
        for (int glyph = 0; glyph < glyphs.length; glyph++) {
            for (int row = 0; row < 7; row++) {
                for (int column = 0; column < 5; column++) {
                    if (glyphs[glyph][row].charAt(column) != '1') continue;
                    float x = left + (glyph * 6 + column) * cell;
                    float y = (3.5f - row) * cell;
                    box(mesh, x, y - cell, .001f, x + cell, y, .025f, 0xFFFFFF);
                }
            }
        }
        return List.copyOf(mesh);
    }

    private static void box(List<Vertex> mesh, float x0, float y0, float z0,
                            float x1, float y1, float z1, int color) {
        // All faces have outward winding; sides are darker to make the extrusion visible.
        quad(mesh, color, x0,y0,z1, x1,y0,z1, x1,y1,z1, x0,y1,z1);
        quad(mesh, shade(color, .65f), x1,y0,z0, x0,y0,z0, x0,y1,z0, x1,y1,z0);
        quad(mesh, shade(color, .72f), x0,y0,z0, x0,y0,z1, x0,y1,z1, x0,y1,z0);
        quad(mesh, shade(color, .82f), x1,y0,z1, x1,y0,z0, x1,y1,z0, x1,y1,z1);
        quad(mesh, shade(color, .9f), x0,y1,z1, x1,y1,z1, x1,y1,z0, x0,y1,z0);
        quad(mesh, shade(color, .55f), x0,y0,z0, x1,y0,z0, x1,y0,z1, x0,y0,z1);
    }

    private static int shade(int rgb, float brightness) {
        return (Math.round(((rgb >> 16) & 255) * brightness) << 16)
                | (Math.round(((rgb >> 8) & 255) * brightness) << 8)
                | Math.round((rgb & 255) * brightness);
    }

    private static void quad(List<Vertex> mesh, int rgb, float... positions) {
        for (int i = 0; i < positions.length; i += 3)
            mesh.add(new Vertex(positions[i], positions[i + 1], positions[i + 2], rgb));
    }

    private record Vertex(float x, float y, float z, int rgb) {}
}
