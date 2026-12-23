package com.junction.armorcalc;

import java.io.File;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

public class ArmorConfig {

    // -----------------------------------------------------------------------
    // Public fields read by the mixin
    // -----------------------------------------------------------------------

    public static FormulaMode formulaMode = FormulaMode.HYPERBOLIC;
    public static float scale = 0.08f;
    public static float minIncomingPercent = 0.01f;
    public static boolean debugLog = false;

    // -----------------------------------------------------------------------
    // Formula enum
    // -----------------------------------------------------------------------

    public enum FormulaMode {
        /**
         * damage / (1 + armor * scale)
         *
         * Smoothly diminishing returns. Armor is always worth something but
         * never reaches full absorption. Recommended default.
         *
         * Tuning: scale=0.08 gives iron ~42% incoming, TF Dragon ~14% incoming.
         * Raise scale to make armor stronger overall; lower to weaken it.
         */
        HYPERBOLIC,

        /**
         * damage * exp(-armor * scale)
         *
         * Exponential decay. Very similar feel to HYPERBOLIC but drops off
         * faster at mid-range and more slowly at extremes.
         *
         * Tuning: scale=0.03 gives iron ~60% incoming, TF Dragon ~11% incoming.
         */
        EXPONENTIAL,

        /**
         * damage * max(minIncomingPercent, 1 - log(1 + armor) * scale)
         *
         * Logarithmic reduction. Strong at low armor values, flattens out at
         * high values, never goes below minIncomingPercent.
         *
         * Tuning: scale=0.20 gives iron ~42% incoming, TF Dragon ~13% incoming.
         * minIncomingPercent sets the floor (default 0.01 = 1% incoming).
         */
        LOGARITHMIC,

        /**
         * damage * max(minIncomingPercent, 1 - sqrt(armor) * scale)
         *
         * Square-root reduction. Very strong at low armor values, slower growth
         * at high values. Hits the minIncomingPercent floor if armor is high enough.
         *
         * Tuning: scale=0.10 gives iron ~59% incoming, TF Dragon ~13% incoming.
         * minIncomingPercent sets the floor.
         */
        SQRT,

        /**
         * Vanilla 1.7.10 behaviour: damage * (25 - armor) / 25, hard-capped at 25.
         * Included for reference / easy A-B comparison. Above armor=25 = 0 damage.
         */
        VANILLA
    }

    // -----------------------------------------------------------------------
    // Config keys and comments
    // -----------------------------------------------------------------------

    private static final String CAT = Configuration.CATEGORY_GENERAL;

    private static final String MODE_COMMENT = "Which armor reduction formula to use.\n"
        + "Options: HYPERBOLIC, EXPONENTIAL, LOGARITHMIC, SQRT, VANILLA\n"
        + "\n"
        + "Quick comparison at key armor values (% of raw damage that lands):\n"
        + "\n"
        + "  Armor | HYPER(0.08) | EXP(0.03) | LOG(0.20) | SQRT(0.10) | VANILLA\n"
        + "  ------+------------------------+-------------+-----------+-----------+------------+--------\n"
        + "      0 |     100%    |    100%   |    100%   |    100%    |   100%\n"
        + "      7 |      64%    |     81%   |     58%   |     74%    |    72%\n"
        + "     13 |      49%    |     68%   |     47%   |     64%    |    48%\n"
        + "     17 |      42%    |     60%   |     42%   |     59%    |    32%\n"
        + "     25 |      33%    |     47%   |     35%   |     50%    |     0%\n"
        + "     33 |      27%    |     37%   |     30%   |     43%    |     0%\n"
        + "     50 |      20%    |     22%   |     21%   |     29%    |     0%\n"
        + "     67 |      16%    |     13%   |     16%   |     18%    |     0%\n"
        + "     75 |      14%    |     11%   |     13%   |     13%    |     0%\n";

    private static final String SCALE_COMMENT = "Scaling constant for the chosen formula. Higher = more reduction per armor point.\n"
        + "Sensible ranges per formula:\n"
        + "  HYPERBOLIC:  0.04 (weaker) to 0.12 (stronger). Default: 0.08\n"
        + "  EXPONENTIAL: 0.01 (weaker) to 0.05 (stronger). Default: 0.03\n"
        + "  LOGARITHMIC: 0.10 (weaker) to 0.30 (stronger). Default: 0.20\n"
        + "  SQRT:        0.06 (weaker) to 0.14 (stronger). Default: 0.10\n"
        + "  VANILLA:     Ignored (always uses hard cap at 25).";

    private static final String FLOOR_COMMENT = "Minimum fraction of raw damage that always lands, regardless of armor.\n"
        + "Applies to LOGARITHMIC and SQRT (which can otherwise reach 0).\n"
        + "Ignored by HYPERBOLIC, EXPONENTIAL, and VANILLA.\n"
        + "0.01 = 1%% incoming (default). 0.05 = 5%% incoming. 0.0 = no floor.";

    private static final String DEBUG_COMMENT = "If true, prints every armor calculation to the log as:\n"
        + "  [ArmorCalcMixin] formula=X scale=Y armor=Z raw=W -> landed=V\n"
        + "Use this to confirm the mixin is firing and to verify damage values.\n"
        + "Disable in production — it logs on every hit and will spam the console.";

    // -----------------------------------------------------------------------
    // Load
    // -----------------------------------------------------------------------

    public static void load(File configFile) {
        Configuration cfg = new Configuration(configFile);
        cfg.load();

        Property modeProp = cfg.get(CAT, "formulaMode", FormulaMode.HYPERBOLIC.name(), MODE_COMMENT);
        modeProp.setValidValues(validModeNames());
        String modeStr = modeProp.getString()
            .toUpperCase();
        try {
            formulaMode = FormulaMode.valueOf(modeStr);
        } catch (IllegalArgumentException e) {
            ArmorCalcMixin.LOG.warn("ArmorCalcMixin: Unknown formulaMode '{}', falling back to HYPERBOLIC.", modeStr);
            formulaMode = FormulaMode.HYPERBOLIC;
        }

        Property scaleProp = cfg.get(CAT, "scale", 0.08, SCALE_COMMENT);
        scaleProp.setMinValue(0.001);
        scaleProp.setMaxValue(10.0);
        scale = (float) scaleProp.getDouble(0.08);

        Property floorProp = cfg.get(CAT, "minIncomingPercent", 0.01, FLOOR_COMMENT);
        floorProp.setMinValue(0.0);
        floorProp.setMaxValue(1.0);
        minIncomingPercent = (float) floorProp.getDouble(0.01);

        Property debugProp = cfg.get(CAT, "debugLog", false, DEBUG_COMMENT);
        debugLog = debugProp.getBoolean(false);

        if (cfg.hasChanged()) cfg.save();

        ArmorCalcMixin.LOG.info(
            "ArmorCalcMixin config: formula={}, scale={}, minIncoming={}%, debugLog={}",
            formulaMode,
            scale,
            minIncomingPercent * 100f,
            debugLog);
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private static String[] validModeNames() {
        FormulaMode[] modes = FormulaMode.values();
        String[] names = new String[modes.length];
        for (int i = 0; i < modes.length; i++) names[i] = modes[i].name();
        return names;
    }
}
