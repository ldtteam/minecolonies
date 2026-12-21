package com.minecolonies.core.util;

/**
 * Utility class for experience calculation.
 */
public final class ExperienceUtils
{
    /**
     * The number to calculate the experienceLevel of the citizen.
     */
    private static final double EXPERIENCE_MULTIPLIER = 1D;

    /**
     * The number to create a percentage from another number (ex. 100*0.25 = 25).
     */
    private static final double PERCENT_MULTIPLIER = 100D;

    /**
     * Private constructor to hide the public one.
     */
    private ExperienceUtils()
    {
    }

    /**
     * Calculates how much percent of the current level have been completed.
     *
     * @param experience the current amount of xp.
     * @param level      the current level.
     * @return the percentage.
     */
    public static double getPercentOfLevelCompleted(final double experience, final int level)
    {
        final double thisLvlExp = getXPNeededForOnlyLevel(level);
        final double lastLvlExp = getXPNeededForNextLevel(level) - thisLvlExp;
        final double currentExp = experience - lastLvlExp;

        return Math.min(PERCENT_MULTIPLIER,
          PERCENT_MULTIPLIER
            - ((thisLvlExp
                  - currentExp)
                 / thisLvlExp)
                * PERCENT_MULTIPLIER);
    }

    /**
     * Calculates the xp needed for the next level.
     *
     * @param currentLevel the currentLevel of the citizen
     * @return the xp in int
     */
    private static double getXPNeededForOnlyLevel(final int currentLevel)
    {
        if (currentLevel == 0)
        {
            return getXPNeededForNextLevel(currentLevel);
        }
        return getXPNeededForNextLevel(currentLevel)
                 - getXPNeededForNextLevel(currentLevel - 1);
    }

    /**
     * Calculates the xp needed for the next level.
     * 1-2: 6xp
     * 2-3: 11xp
     * 3-4: 16xp
     * 5-6: 26xp
     * 9-10: 49xp
     * 15-16: 92xp
     * 20-21: 141xp
     * 30-31: 286xp
     * 40-41: 521xp
     * 50-51: 876xp
     * 60-61: 1381xp
     * 70-71: 2066xp
     * 80-81: 2961xp
     * 90-91: 4096xp
     *
     * (Minecraft player xp levels:)
     * 0-15: 315xp
     * 0-20: 550xp
     * 0-30: 1395xp
     * 15-16: 37xp
     * 20-21: 62xp
     * 30-31: 112xp
     * 40-41: 202xp
     * @param currentLevel the currentLevel of the citizen
     * @return the xp in int
     */
    public static double getXPNeededForNextLevel(final int currentLevel)
    {
        if (currentLevel <= 0)
        {
            return 1;
        }

        return Math.max(1, 1 + EXPERIENCE_MULTIPLIER *
                                 5 * currentLevel + 0.005 * (currentLevel * currentLevel * currentLevel));
    }

    /**
     * Calculate level depending on the experience.
     *
     * @param xp the experience to calculate it for.
     * @return the correct level.
     */
    public static int calculateLevel(final double xp)
    {
        int startLevel = 0;
        while (getXPNeededForNextLevel(startLevel) < xp)
        {
            startLevel++;
        }
        return startLevel;
    }
}
