package model;

import java.util.ArrayList;
import java.util.List;

public class Mission {
    private int missionID, facilityID;
    private String title;
    private boolean isActive;
    private Rules rulesType;

    /**
     * for creation of a new model.Mission.
     *
     * @param title
     * @param facilityID
     */
    public Mission(String title, int facilityID, boolean isActive, Rules rulesType) {
        this(-1,title,facilityID,isActive,rulesType);
    }


    /**
     * for storage of existing mission.
     *
     * @param missionID
     * @param title
     * @param facilityID
     */
    public Mission(int missionID, String title, int facilityID, boolean isActive, Rules rulesType) {
        this.missionID = missionID;
        this.title = title;
        this.facilityID = facilityID;
        setIsActive(isActive);
        this.rulesType = rulesType;
    }

    public int getMissionID() {
        return  this.missionID;
    }

    public String getTitle() {
        return this.title;
    }

    public int getFacilityID() {
        return this.facilityID;
    }

    public boolean isActive(){
        return isActive;
    }

    public void setIsActive(boolean isActive){
        this.isActive = isActive;
    }



    public Rules getRulesType() {
        return rulesType;
    }

    // Escape a value for a JSON string: backslash first,
    // so the escapes added below are not escaped again.
    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    public List<String> getJSONBriefs(List<Brief> briefs) {
        List<String> lineList = new ArrayList<>();

        //Begin JSON file
        lineList.add("{");

        // Add mission title to JSON file
        lineList.add("  \"title\": \"" + escapeJson(title) + "\",");

        // Add mission ID to JSON file
        lineList.add("  \"missionID\": \"" + missionID + "\",");

        // Open list of briefs
        lineList.add("  \"briefs\": [");

        for (int briefIdx = 0; briefIdx < briefs.size(); briefIdx++) {
            Brief brief = briefs.get(briefIdx);

            lineList.add("    {");

            lineList.add("      \"briefID\": " + brief.getBriefID() + ",");

            lineList.add("      \"title\": \"" + escapeJson(brief.getTitle()) + "\",");

            lineList.add("      \"date\": \"" + escapeJson(brief.getDate()) + "\",");

            lineList.add("      \"content\": \"" + escapeJson(brief.getContent()) + "\"");

            if (briefIdx == (briefs.size() - 1)) {
                lineList.add("    }");
            } else {
                lineList.add("    },");
            }
        }

        lineList.add("  ]");

        lineList.add("}");

        return lineList;

    }

    public enum Rules {
        MOSCOW,
        LONDON
    }
}
