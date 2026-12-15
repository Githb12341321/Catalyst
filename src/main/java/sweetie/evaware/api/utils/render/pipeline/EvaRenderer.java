package sweetie.evaware.api.utils.render.pipeline;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.DynamicUniformStorage;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.ProjectionMatrix2;
import net.minecraft.client.texture.TextureSetup;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.Window;
import net.minecraft.client.util.math.MatrixStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import sweetie.evaware.api.system.interfaces.QuickImports;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;

public final class EvaRenderer implements QuickImports {
    private static final EvaRenderer INSTANCE = new EvaRenderer();
    private static final int MIN_BUFFER_SIZE = 4096;

    private final BufferAllocator allocator = new BufferAllocator(786432);
    private final List<Command> commands = new ArrayList<>();
    private final Map<VertexFormat, VertexStorage> storages = new HashMap<>();
    private final MatrixStack matrices = new MatrixStack();

    private @Nullable DynamicUniformStorage<EvaUniform> uniforms;
    private @Nullable ProjectionMatrix2 projection;
    private final Deque<ScissorBox> scissorStack = new ArrayDeque<>();
    private @Nullable ScissorBox scissor;

    public static EvaRenderer getInstance() {
        return INSTANCE;
    }

    public MatrixStack matrices() {
        return matrices;
    }

    public BufferBuilder begin(RenderPipeline pipeline) {
        return new BufferBuilder(allocator, pipeline.getVertexFormatMode(), pipeline.getVertexFormat());
    }

    public void submit(BufferBuilder builder, RenderPipeline pipeline, TextureSetup texture, EvaUniform uniform) {
        BuiltBuffer built = builder.endNullable();
        if (built == null) return;
        commands.add(new Command(built, pipeline, texture, uniform, scissor));
    }

    public void submit(BufferBuilder builder, RenderPipeline pipeline, EvaUniform uniform) {
        submit(builder, pipeline, TextureSetup.empty(), uniform);
    }

    public GpuBufferSlice writeUniform(EvaUniform uniform) {
        if (uniforms == null) uniforms = new DynamicUniformStorage<>("EvaWare Params", EvaUniform.SIZE, 512);
        return uniforms.write(uniform);
    }

    public void fullscreen(RenderPipeline pipeline, Framebuffer target, GpuTextureView source, GpuSampler sampler, EvaUniform uniform) {
        GpuBufferSlice slice = writeUniform(uniform);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "EvaWare post", target.getColorAttachmentView(), OptionalInt.empty(), null, OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform(EvaPipelines.UBO, slice);
            pass.bindTexture("InSampler", source, sampler);
            pass.draw(0, 3);
        }
    }

    public void pushScissor(float x, float y, float width, float height) {
        Window window = mc.getWindow();
        float scale = (float) window.getScaleFactor();
        int fbW = window.getFramebufferWidth();
        int fbH = window.getFramebufferHeight();

        int x1 = Math.max(0, Math.round(x * scale));
        int y1 = Math.max(0, Math.round((window.getScaledHeight() - y - height) * scale));
        int x2 = Math.min(fbW, Math.round((x + width) * scale));
        int y2 = Math.min(fbH, Math.round((window.getScaledHeight() - y) * scale));

        if (!scissorStack.isEmpty()) {
            ScissorBox parent = scissorStack.peek();
            x1 = Math.max(x1, parent.x);
            y1 = Math.max(y1, parent.y);
            x2 = Math.min(x2, parent.x + parent.width);
            y2 = Math.min(y2, parent.y + parent.height);
        }

        ScissorBox next = new ScissorBox(x1, y1, Math.max(0, x2 - x1), Math.max(0, y2 - y1));
        scissorStack.push(next);
        scissor = next;
    }

    public void popScissor() {
        if (!scissorStack.isEmpty()) {
            scissorStack.pop();
        }
        scissor = scissorStack.peek();
    }

    public void flush() {
        if (commands.isEmpty()) {
            if (uniforms != null) uniforms.clear();
            allocator.clear();
            return;
        }

        Window window = mc.getWindow();
        Framebuffer framebuffer = mc.getFramebuffer();
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

        if (projection == null) projection = new ProjectionMatrix2("evaware", 1000f, 11000f, true);
        if (uniforms == null) uniforms = new DynamicUniformStorage<>("EvaWare Params", EvaUniform.SIZE, 512);

        int[] baseVertices = uploadVertices(encoder);

        int maxIndices = 0;
        for (Command command : commands) maxIndices = Math.max(maxIndices, command.built.getDrawParameters().indexCount());

        RenderSystem.ShapeIndexBuffer shape = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
        GpuBuffer indexBuffer = shape.getIndexBuffer(maxIndices);
        VertexFormat.IndexType indexType = shape.getIndexType();

        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(projection.set((float) window.getFramebufferWidth() / window.getScaleFactor(), (float) window.getFramebufferHeight() / window.getScaleFactor()), ProjectionType.ORTHOGRAPHIC);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(new Matrix4f().setTranslation(0f, 0f, -11000f), new Vector4f(1f, 1f, 1f, 1f), new Vector3f(), new Matrix4f());

        GpuBufferSlice[] slices = new GpuBufferSlice[commands.size()];
        for (int i = 0; i < commands.size(); i++) slices[i] = uniforms.write(commands.get(i).uniform);

        try (RenderPass pass = encoder.createRenderPass(() -> "EvaWare GUI", framebuffer.getColorAttachmentView(), OptionalInt.empty(), framebuffer.useDepthAttachment ? framebuffer.getDepthAttachmentView() : null, OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);

            for (int i = 0; i < commands.size(); i++) {
                Command command = commands.get(i);

                pass.setPipeline(command.pipeline);
                pass.setVertexBuffer(0, storages.get(command.pipeline.getVertexFormat()).buffer);
                pass.setUniform(EvaPipelines.UBO, slices[i]);

                if (command.scissor != null) {
                    pass.enableScissor(command.scissor.x, command.scissor.y, Math.max(0, command.scissor.width), Math.max(0, command.scissor.height));
                } else {
                    pass.disableScissor();
                }

                if (command.texture.texure0() != null) pass.bindTexture("Sampler0", command.texture.texure0(), command.texture.sampler0());

                pass.setIndexBuffer(indexBuffer, indexType);
                pass.drawIndexed(baseVertices[i], 0, command.built.getDrawParameters().indexCount(), 1);
            }
        }

        RenderSystem.restoreProjectionMatrix();
        uniforms.clear();
        for (Command command : commands) command.built.close();
        commands.clear();
        allocator.clear();
        scissorStack.clear();
        scissor = null;
    }

    private int[] uploadVertices(CommandEncoder encoder) {
        Map<VertexFormat, Integer> sizes = new HashMap<>();
        int[] offsets = new int[commands.size()];
        int[] baseVertices = new int[commands.size()];

        for (int i = 0; i < commands.size(); i++) {
            Command command = commands.get(i);
            VertexFormat format = command.pipeline.getVertexFormat();
            int offset = sizes.getOrDefault(format, 0);

            offsets[i] = offset;
            baseVertices[i] = offset / format.getVertexSize();
            sizes.put(format, offset + command.built.getDrawParameters().vertexCount() * format.getVertexSize());
        }

        sizes.forEach((format, size) -> storages.computeIfAbsent(format, VertexStorage::new).ensureCapacity(size));

        for (int i = 0; i < commands.size(); i++) {
            Command command = commands.get(i);
            VertexFormat format = command.pipeline.getVertexFormat();
            int size = command.built.getDrawParameters().vertexCount() * format.getVertexSize();
            encoder.writeToBuffer(storages.get(format).buffer.slice(offsets[i], size), command.built.getBuffer());
        }

        return baseVertices;
    }

    private static final class VertexStorage {
        private final VertexFormat format;
        private GpuBuffer buffer;
        private int capacity;

        private VertexStorage(VertexFormat format) {
            this.format = format;
        }

        private void ensureCapacity(int size) {
            if (buffer != null && capacity >= size) return;
            if (buffer != null) buffer.close();
            capacity = Math.max(size, MIN_BUFFER_SIZE);
            buffer = RenderSystem.getDevice().createBuffer(() -> "EvaWare vertices " + format, GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, capacity);
        }
    }

    private record Command(BuiltBuffer built, RenderPipeline pipeline, TextureSetup texture, EvaUniform uniform, @Nullable ScissorBox scissor) { }

    private record ScissorBox(int x, int y, int width, int height) { }
}
