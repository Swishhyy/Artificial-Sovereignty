package com.swishhyy.artificialsovereignty.client.skin;

import java.util.UUID;

public interface SovereignRenderState {
    void sovereignty$identity(UUID citizen, boolean royal);
    UUID sovereignty$citizen();
    boolean sovereignty$royal();
}
