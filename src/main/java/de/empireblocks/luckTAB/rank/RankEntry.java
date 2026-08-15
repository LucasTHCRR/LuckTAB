package de.empireblocks.luckTAB.rank;

/**
 * A single rank definition, parsed from one line of the {@code prefixes} config list.
 * Lower {@code sortOrder} values mean a higher rank.
 */
public record RankEntry(String group, String prefix, String suffix, String color, int sortOrder) {

    private static final int MAX_TEAM_NAME_LENGTH = 16;

    /**
     * Scoreboard team name used for tab sorting and name tags.
     *
     * <p>The client sorts the tab list by team name, so the sort order has to be
     * zero padded, otherwise {@code lt_10_} would sort between {@code lt_1_} and
     * {@code lt_2_}. Padding also keeps the name unique before the group part, so
     * truncating long names can never merge two ranks into one team.
     */
    public String teamName() {
        String name = ("lt_" + String.format("%03d", sortOrder) + "_" + group)
                .replaceAll("[^a-zA-Z0-9_]", "");
        return name.length() > MAX_TEAM_NAME_LENGTH ? name.substring(0, MAX_TEAM_NAME_LENGTH) : name;
    }
}
