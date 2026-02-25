package com.minecode;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MineCode implements ModInitializer {
    public static final String MOD_ID = "minecode";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("MineCode loaded — press TAB in chat to toggle Claude mode");
    }
}
