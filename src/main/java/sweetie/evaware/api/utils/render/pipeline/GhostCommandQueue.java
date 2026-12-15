package sweetie.evaware.api.utils.render.pipeline;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.*;
import net.minecraft.client.render.block.BlockModelRenderer;
import net.minecraft.client.render.block.MovingBlockRenderState;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.command.RenderCommandQueue;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.BlockStateModel;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

import java.util.List;

/** Local visual copies use the normal entity pipeline, with alpha on every model layer. */
public final class GhostCommandQueue implements OrderedRenderCommandQueue {
    private final RenderCommandQueue delegate;
    private final float opacity;

    public GhostCommandQueue(RenderCommandQueue delegate, float opacity) {
        this.delegate = delegate;
        this.opacity = opacity;
    }

    private int fade(int color) {
        return (Math.round((color >>> 24) * opacity) << 24) | (color & 0xFFFFFF);
    }

    @Override public RenderCommandQueue getBatchingQueue(int order) {
        return new GhostCommandQueue(delegate instanceof OrderedRenderCommandQueue queue
                ? queue.getBatchingQueue(order) : delegate, opacity);
    }

    @Override public <S> void submitModel(Model<? super S> model, S state, MatrixStack matrices,
            RenderLayer layer, int light, int overlay, int color, Sprite sprite, int outline,
            ModelCommandRenderer.CrumblingOverlayCommand crumbling) {
        delegate.submitModel(model, state, matrices, GhostLayers.translucent(layer), light, overlay,
                fade(color), sprite, 0, null);
    }

    @Override public void submitModelPart(ModelPart model, MatrixStack matrices, RenderLayer layer,
            int light, int overlay, Sprite sprite, boolean glint, boolean sheeted, int color,
            ModelCommandRenderer.CrumblingOverlayCommand crumbling, int outline) {
        delegate.submitModelPart(model, matrices, GhostLayers.translucent(layer), light, overlay,
                sprite, false, sheeted, fade(color), null, 0);
    }

    @Override public void submitItem(MatrixStack matrices, ItemDisplayContext context, int light,
            int overlay, int outline, int[] tints, List<BakedQuad> quads, RenderLayer layer, ItemRenderState.Glint glint) {
        // A consumer also fades untinted item quads, whose alpha vanilla otherwise forces to 255.
        submitCustom(matrices, layer, (entry, vertices) -> ItemRenderer.renderItem(context, stack(entry),
                ignored -> vertices, light, overlay, tints, quads, layer, ItemRenderState.Glint.NONE));
    }

    @Override public void submitBlock(MatrixStack matrices, BlockState state, int light, int overlay, int outline) {
        RenderLayer layer = BlockRenderLayers.getEntityBlockLayer(state);
        submitCustom(matrices, layer, (entry, vertices) -> MinecraftClient.getInstance().getBlockRenderManager()
                .renderBlockAsEntity(state, stack(entry), ignored -> vertices, light, overlay));
    }

    @Override public void submitBlockStateModel(MatrixStack matrices, RenderLayer layer, BlockStateModel model,
            float red, float green, float blue, int light, int overlay, int outline) {
        submitCustom(matrices, layer, (entry, vertices) -> BlockModelRenderer.render(entry, vertices,
                model, red, green, blue, light, overlay));
    }

    @Override public void submitCustom(MatrixStack matrices, RenderLayer layer, Custom custom) {
        delegate.submitCustom(matrices, GhostLayers.translucent(layer),
                (entry, vertices) -> custom.render(entry, new FadingConsumer(vertices)));
    }

    private static MatrixStack stack(MatrixStack.Entry entry) {
        MatrixStack result = new MatrixStack();
        result.peek().getPositionMatrix().set(entry.getPositionMatrix());
        result.peek().getNormalMatrix().set(entry.getNormalMatrix());
        return result;
    }

    // Copies have no labels, shadows, leashes, fire, world particles or moving-block entities.
    @Override public void submitShadowPieces(MatrixStack m, float r, List<EntityRenderState.ShadowPiece> p) {}
    @Override public void submitLabel(MatrixStack m, Vec3d p, int y, Text t, boolean s, int l, double d, CameraRenderState c) {}
    @Override public void submitText(MatrixStack m, float x, float y, OrderedText t, boolean s, TextRenderer.TextLayerType type, int c, int b, int l, int o) {}
    @Override public void submitFire(MatrixStack m, EntityRenderState s, Quaternionf q) {}
    @Override public void submitLeash(MatrixStack m, EntityRenderState.LeashData s) {}
    @Override public void submitMovingBlock(MatrixStack m, MovingBlockRenderState s) {}
    @Override public void submitCustom(LayeredCustom custom) {}

    private final class FadingConsumer implements VertexConsumer {
        private final VertexConsumer vertices;
        FadingConsumer(VertexConsumer vertices) { this.vertices = vertices; }
        @Override public VertexConsumer vertex(float x, float y, float z) { vertices.vertex(x,y,z); return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { vertices.color(r,g,b,Math.round(a * opacity)); return this; }
        @Override public VertexConsumer color(int color) { vertices.color(fade(color)); return this; }
        @Override public VertexConsumer texture(float u, float v) { vertices.texture(u,v); return this; }
        @Override public VertexConsumer overlay(int u, int v) { vertices.overlay(u,v); return this; }
        @Override public VertexConsumer light(int u, int v) { vertices.light(u,v); return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { vertices.normal(x,y,z); return this; }
        @Override public VertexConsumer lineWidth(float width) { vertices.lineWidth(width); return this; }
    }
}
