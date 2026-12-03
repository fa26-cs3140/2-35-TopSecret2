package model;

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
     */    //TODO update isActive, rulesType property
    public Mission(String title, int facilityID, boolean isActive, Rules rulesType) {
        this(-1,title,facilityID,isActive,rulesType);
    }


    /**
     * for storage of existing mission.
     *
     * @param missionID
     * @param title
     * @param facilityID
     */    //TODO update isActive, rulesType property
    public Mission(int missionID, String title, int facilityID, boolean isActive, Rules rulesType) {
        this.missionID = missionID;
        this.title = title;
        this.facilityID = facilityID;
        this.isActive = isActive;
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

    public enum Rules {
        MOSCOW,
        LONDON
    }
}
