package net.minecraft.client.render;

import org.lwjgl.opengl.GLContext;

public class OpenGlCapabilities {
    private static boolean USE_OCCLUSION_QUERY = false;

    public boolean glArbOcclusionQuery() {
        return USE_OCCLUSION_QUERY && GLContext.getCapabilities().GL_ARB_occlusion_query;
    }
}
