package de.empireblocks.luckTAB.rank;

public record RankEntry(String group, String prefix, String suffix, String color, int sortOrder) {

    private static final int MAX_TEAM_NAME_LENGTH = 16;

    public String teamName() {
        String name = ("lt_" + String.format("%03d", sortOrder) + "_" + group)
                .replaceAll("[^a-zA-Z0-9_]", "");
        return name.length() > MAX_TEAM_NAME_LENGTH ? name.substring(0, MAX_TEAM_NAME_LENGTH) : name;
    }

    public String colorOrReset() {
        return color.isEmpty() ? "&r" : color;
    }
}
