package com.modswitch;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ModSwitch implements ModInitializer {

	public static final String MOD_ID =
			"modswitch";

	public static final Logger LOGGER =
			LoggerFactory.getLogger(
					MOD_ID
			);

	@Override
	public void onInitialize() {
		/*
		 * ModSwitch functionality is client-side.
		 *
		 * The main initializer intentionally does not perform
		 * any work here.
		 */
	}
}