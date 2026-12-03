package model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MissionTest {

    @Test
    void constructorStoresMissionFields() {
        Mission m1 = new  Mission("model.Mission 1", 1, false, Mission.Rules.LONDON);

        assertEquals(-1, m1.getMissionID());
        assertEquals("model.Mission 1", m1.getTitle());
        assertEquals(1, m1.getFacilityID());
        assertFalse(m1.isActive());
        assertEquals(Mission.Rules.LONDON, m1.getRulesType());
    }

    @Test
    void constructorStoresMissionFields1() {
        Mission m1 = new  Mission(5,"model.Mission 1", 1,true, Mission.Rules.LONDON);

        assertEquals(5, m1.getMissionID());
        assertEquals("model.Mission 1", m1.getTitle());
        assertEquals(1, m1.getFacilityID());
        assertTrue(m1.isActive());
        assertEquals(Mission.Rules.LONDON, m1.getRulesType());
    }

    @Test
    void constructorStoresMissionFields2() {
        Mission m1 = new Mission("model.Mission 1", 1,false,  Mission.Rules.LONDON);
        Mission m3 = new Mission("model.Mission 2", 3,true, Mission.Rules.MOSCOW);

        assertEquals(-1, m1.getMissionID());
        assertEquals("model.Mission 1", m1.getTitle());
        assertEquals(1, m1.getFacilityID());
        assertFalse(m1.isActive());
        assertEquals(Mission.Rules.LONDON, m1.getRulesType());

        assertEquals(-1, m3.getMissionID());
        assertEquals("model.Mission 2", m3.getTitle());
        assertEquals(3, m3.getFacilityID());
        assertTrue(m3.isActive());
        assertEquals(Mission.Rules.MOSCOW, m3.getRulesType());
    }

    @Test
    void setIsActiveTest() {
        Mission m1 = new Mission("model.Mission 1", 1,false, Mission.Rules.LONDON);
        assertFalse(m1.isActive());

        m1.setIsActive(true);
        assertTrue(m1.isActive());

        m1.setIsActive(false);
        assertFalse(m1.isActive());
    }

    @Test
    void getRulesTypeTest() {
        Mission m1 = new Mission("model.Mission 1", 1,false, Mission.Rules.LONDON);
        assertEquals(Mission.Rules.LONDON, m1.getRulesType());
    }
}
