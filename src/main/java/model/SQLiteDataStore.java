package model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class SQLiteDataStore implements DataStoreInterface, AutoCloseable {


    private static final String DATABASE_URL = "jdbc:sqlite:data.db";

    private final String databaseUrl;
    private Connection connection;

    public SQLiteDataStore() {
        this(DATABASE_URL);
    }

    // Package-private constructor for tests using a temporary database.
    public SQLiteDataStore(String databaseUrl) {
        this.databaseUrl = databaseUrl;
        initDatabase();

        importDatasetTsv("countries.tsv", "countries");
        importDatasetTsv("facilities.tsv", "facilities");
        importDatasetTsv("missions.tsv", "missions");
        importDatasetTsv("briefs.tsv", "briefs");
        importDatasetTsv("agents.tsv", "agents");
    }

    @Override
    public void initDatabase() {
        try {
            if (connection == null || connection.isClosed()) {
                connection = DriverManager.getConnection(databaseUrl);
            }

            String usersInitSql = """
                    CREATE TABLE IF NOT EXISTS users (
                        user_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                        username TEXT NOT NULL UNIQUE
                    )
                    """;

            String logsInitSql = """
                    CREATE TABLE IF NOT EXISTS logs (
                        log_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_ID INTEGER  NOT NULL REFERENCES users(user_ID),
                        action INTEGER NOT NULL,
                        record TEXT NOT NULL,
                        time TEXT NOT NULL
                    )
                    """;

            String facilitiesInitSql = """
                    CREATE TABLE IF NOT EXISTS facilities (
                    facility_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                    country_ID INTEGER REFERENCES countries(country_ID),
                    name TEXT NOT NULL UNIQUE,
                    abbreviation TEXT NOT NULL UNIQUE
                    )
                    """;

            String missionsInitSql = """
                CREATE TABLE IF NOT EXISTS missions (
                    mission_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                    facility_ID INTEGER NOT NULL REFERENCES facilities(facility_ID) ON DELETE CASCADE,
                    title TEXT NOT NULL,
        
                    status TEXT NOT NULL
                        CHECK (status IN ('Active', 'Inactive')),
        
                    rules TEXT NOT NULL
                        CHECK (rules IN ('MOSCOW', 'LONDON')),
        
                    UNIQUE (mission_ID, facility_ID)
                )
                """;

            String briefsInitSql = """
                    CREATE TABLE IF NOT EXISTS briefs (
                        brief_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                        mission_ID INTEGER NOT NULL REFERENCES missions(mission_ID) ON DELETE CASCADE,
                        title TEXT NOT NULL,
                        date TEXT NOT NULL,
                        content TEXT NOT NULL
                    )
                    """;

            String agentsInitSql = """
                CREATE TABLE IF NOT EXISTS agents (
                    agent_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                    facility_ID INTEGER NOT NULL REFERENCES facilities(facility_ID) ON DELETE CASCADE,
                    name TEXT NOT NULL,
                    date_of_birth TEXT NOT NULL,
                    date_of_death TEXT,
                    notes TEXT,
                    status TEXT NOT NULL
                        CHECK (status IN ('ACTIVE', 'INACTIVE', 'DEAD')),
                    CHECK (
                        date_of_death IS NULL
                        OR date_of_death >= date_of_birth
                    ),
                    CHECK (
                        (status = 'DEAD' AND date_of_death IS NOT NULL)
                        OR
                        (status IN ('ACTIVE', 'INACTIVE') AND date_of_death IS NULL)
                    )
                )
                """;
            String missionAgentsInitSql = """
                    CREATE TABLE IF NOT EXISTS mission_agents (
                        agent_ID INTEGER NOT NULL REFERENCES agents(agent_ID) ON DELETE CASCADE,
                        mission_ID INTEGER NOT NULL REFERENCES missions(mission_ID) ON DELETE CASCADE,
                        PRIMARY KEY (agent_ID, mission_ID)
                    )
                    """;
            String agentsMissionsHistoryInitSql = """
                CREATE TABLE IF NOT EXISTS agents_missions_history (
                    agent_ID INTEGER NOT NULL REFERENCES agents(agent_ID) ON DELETE CASCADE,
                    mission_ID INTEGER NOT NULL REFERENCES missions(mission_ID) ON DELETE CASCADE,
                    PRIMARY KEY (agent_ID, mission_ID)
                )
                """;

            String messagesInitSql = """
                    CREATE TABLE IF NOT EXISTS messages (
                        message_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                        sender_user_ID INTEGER NOT NULL REFERENCES users(user_ID) ON DELETE CASCADE,
                        recipient_agent_ID INTEGER NOT NULL REFERENCES agents(agent_ID) ON DELETE CASCADE,
                        content TEXT NOT NULL,
                        read_status INTEGER NOT NULL
                    )
                    """;

            String countriesInitSql = """
                    CREATE TABLE IF NOT EXISTS countries (
                        country_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                        name TEXT NOT NULL UNIQUE
                    )
                    """;

            //use this if 2 foreign key constraint is not working for mission_ID
//            String clearAgentMissionTriggerSql = """
//                CREATE TRIGGER IF NOT EXISTS clear_agent_mission_on_delete
//                BEFORE DELETE ON missions
//                FOR EACH ROW
//                BEGIN
//                    UPDATE agents
//                    SET mission_ID = NULL
//                    WHERE mission_ID = OLD.mission_ID;
//                END;
//                """;


            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");

                statement.execute(usersInitSql);
                statement.execute(logsInitSql);
                statement.execute(countriesInitSql);
                statement.execute(facilitiesInitSql);
                statement.execute(missionsInitSql);
                statement.execute(briefsInitSql);
                statement.execute(agentsInitSql);
                statement.execute(missionAgentsInitSql);
                statement.execute(agentsMissionsHistoryInitSql);
                statement.execute(messagesInitSql);
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to initialize the data database.", e);
        }
    }


    @Override
    public void importDatasetTsv(String fileName, String table) {
        //checking if table is empty. if empty, import tsv
        String sql = "SELECT COUNT(*) FROM " + table;
        try (Statement statement = connection.createStatement();
             ResultSet results = statement.executeQuery(sql)) {

            if (!(results.next() && results.getInt(1) == 0)) {
                return;
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to check the mission database.", e);
        }


        InputStream input = getClass()
                .getClassLoader()
                .getResourceAsStream("dataset/" + fileName);

        if (input == null) {
            throw new IllegalStateException(
                    "Could not find resource: dataset/" + fileName);
        }

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {

            importTsvReader(reader, table);


        } catch (IOException e) {
            throw new IllegalStateException(
                    "Failed to import the default tsv " + fileName, e);
        }
    }

    private void importTsvReader(BufferedReader reader, String table) throws IOException {
        String header = reader.readLine();

        if (header == null) {
            throw new IllegalArgumentException("The TSV file is empty.");
        }

        if (table.equals("agents")) {
            importAgentsTsvReader(reader, header);
            return;
        }

        String[] cols = header.split("\t");

        String insertSql = """
                INSERT INTO %s (%s)
                VALUES (%s)
                """.formatted(
                table,
                String.join(", ", cols),
                String.join(", ", java.util.Collections.nCopies(cols.length, "?"))
        );

        try {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);

            try (PreparedStatement statement =
                         connection.prepareStatement(insertSql)) {

                String line;

                while ((line = reader.readLine()) != null) {
                    if (line.isBlank()) {
                        continue;
                    }

                    String[] fields = line.split("\t", cols.length);

                    for (String field : fields) {
                        if (field.isEmpty()) {
                            throw new IllegalArgumentException(
                                    "TSV row contains an empty field: " + line);
                        }
                    }

                    for (int i = 1; i <= fields.length; i++) {
                        statement.setString(i, fields[i - 1]);
                    }

                    if (fields.length < cols.length) {
                        for (int i = fields.length + 1; i <= cols.length; i++) {
                            statement.setString(i, null);
                        }
                    }

                    statement.executeUpdate();
                }

                connection.commit();

            } catch (Exception e) {
                connection.rollback();
                throw e;

            } finally {
                connection.setAutoCommit(originalAutoCommit);
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to import TSV data into the database.", e);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to import TSV data.", e);
        }
    }

    private void importAgentsTsvReader(BufferedReader reader, String header) throws IOException {
        String[] cols = header.strip().split("\t");

        if (cols.length != 5
                || !cols[0].equals("name")
                || !cols[1].equals("date_of_birth")
                || !cols[2].equals("facility_ID")
                || !cols[3].equals("mission_ID")
                || !cols[4].equals("status")) {
            throw new IllegalArgumentException("Invalid agents.tsv header.");
        }

        String agentSql = """
        INSERT INTO agents (name, date_of_birth, facility_ID, status)
        VALUES (?, ?, ?, ?)
        """;

        String missionAgentSql = """
        INSERT INTO mission_agents (agent_ID, mission_ID)
        VALUES (?, ?)
        """;

        String historySql = """
        INSERT OR IGNORE INTO agents_missions_history (agent_ID, mission_ID)
        VALUES (?, ?)
        """;

        boolean originalAutoCommit;

        try {
            originalAutoCommit = connection.getAutoCommit();
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to retrieve database auto-commit.", e);
        }

        try {
            connection.setAutoCommit(false);

            try (PreparedStatement agentStatement =
                         connection.prepareStatement(
                                 agentSql, Statement.RETURN_GENERATED_KEYS);
                 PreparedStatement missionAgentStatement =
                         connection.prepareStatement(missionAgentSql);
                 PreparedStatement historyStatement =
                         connection.prepareStatement(historySql)) {

                String line;

                while ((line = reader.readLine()) != null) {
                    if (line.isBlank()) {
                        continue;
                    }

                    String[] fields = line.split("\t", -1);

                    if (fields.length != 5) {
                        throw new IllegalArgumentException(
                                "Invalid agent TSV row: " + line);
                    }

                    for (String field : fields) {
                        if (field.isEmpty()) {
                            throw new IllegalArgumentException(
                                    "TSV row contains an empty field: " + line);
                        }
                    }

                    Agent.Statuses status = Agent.Statuses.valueOf(fields[4]);

                    if (status != Agent.Statuses.ACTIVE) {
                        throw new IllegalArgumentException(
                                "Only active agents can be imported with a mission assignment.");
                    }

                    agentStatement.setString(1, fields[0]);
                    agentStatement.setString(2, fields[1]);
                    agentStatement.setInt(3, Integer.parseInt(fields[2]));
                    agentStatement.setString(4, status.name());

                    agentStatement.executeUpdate();

                    try (ResultSet keys = agentStatement.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException(
                                    "Failed to retrieve generated agent ID");
                        }

                        int agentID = keys.getInt(1);
                        int missionID = Integer.parseInt(fields[3]);

                        // Insert current assignment
                        missionAgentStatement.setInt(1, agentID);
                        missionAgentStatement.setInt(2, missionID);
                        missionAgentStatement.executeUpdate();

                        // Record assignment in mission history
                        historyStatement.setInt(1, agentID);
                        historyStatement.setInt(2, missionID);
                        historyStatement.executeUpdate();
                    }
                }

                connection.commit();

            } catch (Exception e) {
                connection.rollback();
                throw e;
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to import agents TSV data.", e);
        } finally {
            try {
                connection.setAutoCommit(originalAutoCommit);
            } catch (SQLException e) {
                throw new IllegalStateException(
                        "Failed to restore database auto-commit.", e);
            }
        }
    }

    @Override
    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to close the database connection.", e);
        }
    }


    /**
     * adds a new mission to DB
     *
     * @param mission
     * @return the created model.Mission
     * @throws IllegalArgumentException when facility does not exist in DB
     */
    @Override
    public Mission addMission(Mission mission) {
        String sql = """
        INSERT INTO missions (title, facility_ID, status, rules)
        VALUES (?, ?, ?, ?)
        """;

        try (PreparedStatement pstmt = connection.prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {

            pstmt.setString(1, mission.getTitle());
            pstmt.setInt(2, mission.getFacilityID());
            pstmt.setString(3, mission.isActive() ? "Active" : "Inactive");
            pstmt.setString(4, mission.getRulesType().name());

            pstmt.executeUpdate();

            try (ResultSet keys = pstmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return new Mission(
                            keys.getInt(1),
                            mission.getTitle(),
                            mission.getFacilityID(),
                            mission.isActive(),
                            mission.getRulesType()
                    );
                }
            }

            throw new SQLException("Failed to retrieve generated mission ID");

        } catch (SQLException e) {
            throw new IllegalArgumentException(
                    "Failed to add mission. Facility may not exist.", e);
        }
    }

    /**
     * updates an existing mission in DB, the missionID selects which row to overwrite
     *
     * @param mission
     * @return the final model.Mission representation in the database
     * @throws IllegalArgumentException when no mission with that id exists, or the facility does not exist
     */
    @Override
    public Mission updateMission(Mission mission) {
        String sql = """
        UPDATE missions
        SET title = ?, facility_ID = ?, status = ?, rules = ?
        WHERE mission_ID = ?
        """;

        String deleteAssignmentsSql = """
        DELETE FROM mission_agents
        WHERE mission_ID = ?
        """;

        try {
            connection.setAutoCommit(false);

            try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
                pstmt.setString(1, mission.getTitle());
                pstmt.setInt(2, mission.getFacilityID());
                pstmt.setString(3, mission.isActive() ? "Active" : "Inactive");
                pstmt.setString(4, mission.getRulesType().name());
                pstmt.setInt(5, mission.getMissionID());

                if (pstmt.executeUpdate() == 0) {
                    throw new IllegalArgumentException("Mission does not exist.");
                }
            }

            // Remove current agent assignments if the mission is inactive.
            if (!mission.isActive()) {
                try (PreparedStatement pstmt =
                             connection.prepareStatement(deleteAssignmentsSql)) {
                    pstmt.setInt(1, mission.getMissionID());
                    pstmt.executeUpdate();
                }
            }

            connection.commit();
            return mission;

        } catch (SQLException | RuntimeException e) {
            try {
                connection.rollback();
            } catch (SQLException rollbackException) {
                e.addSuppressed(rollbackException);
            }

            throw new IllegalArgumentException(
                    "Failed to update mission. Facility may not exist.", e);

        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException e) {
                throw new IllegalStateException(
                        "Failed to restore database auto-commit mode.", e);
            }
        }
    }



    /**
     * query database to get all agents and return them as {@code List<model.Agent>}
     *
     * @return List<model.Agent>
     */
    @Override
    public List<Agent> listAgents() {
        String sql = """
                SELECT * FROM agents
                """;

        List<Agent> agents = new ArrayList<>();

        try (PreparedStatement pstmt = connection.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {

            while (rs.next()) {
                Agent agent = new Agent(
                        rs.getInt("agent_ID"),
                        rs.getInt("facility_ID"),
                        rs.getString("name"),
                        rs.getString("date_of_birth"),
                        rs.getString("date_of_death"),
                        rs.getString("notes"),
                        Agent.Statuses.valueOf(rs.getString("status"))
                );

                agents.add(agent);
            }

        } catch (SQLException e) {
            throw new IllegalStateException("Failed to retrieve agents", e);
        }

        return agents;
    }

    /**
     * query database to get all facilites and return them as {@code List<model.Facility>}
     *
     * @return List<model.Facility>
     */
    @Override
    public List<Facility> listFacilities() {
        String sql = """
            SELECT facility_ID, name, abbreviation, country_ID
            FROM facilities
            """;

        List<Facility> facilities = new ArrayList<>();

        try (PreparedStatement pstmt = connection.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {

            while (rs.next()) {
                Facility facility = new Facility(
                        rs.getInt("facility_ID"),
                        rs.getString("name"),
                        rs.getString("abbreviation"),
                        rs.getInt("country_ID")
                );

                facilities.add(facility);
            }

        } catch (SQLException e) {
            throw new IllegalStateException("Failed to retrieve facilities", e);
        }

        return facilities;
    }

    /**
     * query database to get all Briefs and return them as {@code List<model.Brief>}
     *
     * @return List<model.Brief>
     */
    @Override
    public List<Brief> listBriefs() {
        String sql = """
                SELECT * FROM briefs
                """;

        List<Brief> briefs = new ArrayList<>();

        try (PreparedStatement pstmt = connection.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {

            while (rs.next()) {
                Brief brief = new Brief(
                        rs.getInt("brief_ID"),
                        rs.getInt("mission_ID"),
                        rs.getString("title"),
                        rs.getString("date"),
                        rs.getString("content")
                );

                briefs.add(brief);
            }

        } catch (SQLException e) {
            throw new IllegalStateException("Failed to retrieve briefs", e);
        }

        return briefs;
    }


    /**
     * get an model.Agent from database by id.
     *
     * @param id the id of the model.Agent to get
     * @return model.Agent object representing the queried model.Agent null if no model.Agent found
     *
     */
    @Override
    public Agent getAgentByID(int id) {
        String sql = """
            SELECT * FROM agents
            WHERE agent_ID = ?
            """;

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, id);

            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return new Agent(
                            rs.getInt("agent_ID"),
                            rs.getInt("facility_ID"),
                            rs.getString("name"),
                            rs.getString("date_of_birth"),
                            rs.getString("date_of_death"),
                            rs.getString("notes"),
                            Agent.Statuses.valueOf(rs.getString("status"))
                    );
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to retrieve agent with ID: " + id, e);
        }

        return null;
    }

    @Override
    public Agent getAgentByName(String name) {
        String sql = """
            SELECT * FROM agents WHERE name = ?;
            """;

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, name);

            try (ResultSet results = stmt.executeQuery()) {
                if (results.next()) {
                    return new Agent(
                            results.getInt("agent_ID"),
                            results.getInt("facility_ID"),
                            results.getString("name"),
                            results.getString("date_of_birth"),
                            results.getString("date_of_death"),
                            results.getString("notes"),
                            Agent.Statuses.valueOf(results.getString("status"))
                    );
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Error retrieving agent with name: " + name, e);
        }

        return null;
    }

    /**
     * get a model.Facility from database by id
     *
     * @param id the id of the model.Facility to get
     * @return model.Facility object representing the queried model.Facility null if no model.Facility found
     */
    @Override
    public Facility getFacility(int id) {
        String sql = """
            SELECT facility_ID, name, abbreviation, country_ID
            FROM facilities
            WHERE facility_ID = ?
            """;

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, id);

            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return new Facility(
                            rs.getInt("facility_ID"),
                            rs.getString("name"),
                            rs.getString("abbreviation"),
                            rs.getInt("country_ID")
                    );
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to retrieve facility with ID: " + id, e);
        }

        return null;
    }

    /**
     * get a model.Brief from database by id
     *
     * @param id the id of the model.Brief to get
     * @return model.Brief object representing the queried model.Brief null if no model.Brief found
     */
    @Override
    public Brief getBrief(int id) {
        String sql = """
                SELECT * FROM briefs
                WHERE brief_ID = ?
                """;

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, id);

            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return new Brief(
                            rs.getInt("brief_ID"),
                            rs.getInt("mission_ID"),
                            rs.getString("title"),
                            rs.getString("date"),
                            rs.getString("content")
                    );
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to retrieve brief with ID: " + id, e);
        }

        return null;
    }

    /**
     * adds an model.Agent to the database, the agentID will be ignored and automatically assigned by the database
     *
     * @param agent
     * @return the final model.Agent representation in the database
     * @throws IllegalArgumentException when mission or facility may not exist, or mission's facility does not match agent's facility
     */
    @Override
    public Agent addAgent(Agent agent) {
        String sql = """
            INSERT INTO agents (facility_ID, name,
                                date_of_birth, date_of_death, notes, status)
            VALUES (?, ?, ?, ?, ?, ?)
            """;

        try (PreparedStatement pstmt = connection.prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {

            pstmt.setInt(1, agent.getFacilityID());
            pstmt.setString(2, agent.getName());
            pstmt.setString(3, agent.getDate_of_birth());
            pstmt.setString(4, agent.getDate_of_death());
            pstmt.setString(5, agent.getNotes());
            pstmt.setString(6, agent.getStatus().name());

            pstmt.executeUpdate();

            try (ResultSet keys = pstmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return new Agent(
                            keys.getInt(1),
                            agent.getFacilityID(),
                            agent.getName(),
                            agent.getDate_of_birth(),
                            agent.getDate_of_death(),
                            agent.getNotes(),
                            agent.getStatus()
                    );
                }
            }

            throw new SQLException("Failed to retrieve generated agent ID");

        } catch (SQLException e) {
            throw new IllegalArgumentException(
                    "Failed to add Agent. Facility may not exist.", e);
        }
    }

    /**
     * updates an existing model.Agent in the database, the agentID selects which row to overwrite
     *
     * @param agent
     * @return the final model.Agent representation in the database
     * @throws IllegalArgumentException when no agent with that id exists, or the facility does not exist
     */
    @Override
    public Agent updateAgent(Agent agent) {
        String sql = """
            UPDATE agents
            SET facility_ID = ?, name = ?,
                date_of_birth = ?, date_of_death = ?,
                notes = ?, status = ?
            WHERE agent_ID = ?
            """;

        String deleteAssignmentsSql = """
        DELETE FROM mission_agents
        WHERE agent_ID = ?
        """;

        try {
            connection.setAutoCommit(false);

            try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
                pstmt.setInt(1, agent.getFacilityID());
                pstmt.setString(2, agent.getName());
                pstmt.setString(3, agent.getDate_of_birth());
                pstmt.setString(4, agent.getDate_of_death());
                pstmt.setString(5, agent.getNotes());
                pstmt.setString(6, agent.getStatus().name());
                pstmt.setInt(7, agent.getAgentID());

                if (pstmt.executeUpdate() == 0) {
                    throw new IllegalArgumentException("Agent does not exist.");
                }
            }

            if (agent.getStatus() != Agent.Statuses.ACTIVE) {
                try (PreparedStatement pstmt =
                             connection.prepareStatement(deleteAssignmentsSql)) {
                    pstmt.setInt(1, agent.getAgentID());
                    pstmt.executeUpdate();
                }
            }

            connection.commit();
            return agent;

        } catch (SQLException e) {
            try {
                connection.rollback();
            } catch (SQLException rollbackException) {
                e.addSuppressed(rollbackException);
            }

            throw new IllegalArgumentException(
                    "Failed to update Agent. Facility may not exist.", e);

        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException e) {
                throw new IllegalStateException(
                        "Failed to restore database auto-commit mode.", e);
            }
        }
    }


    /**
     * add a facility to the database, the facilityID will be ignored and automatically assigned by the database
     *
     * @param facility
     * @return the final model.Facility entry representation in the database
     * @throws IllegalArgumentException when facility name or abbreviation already exists
     */
    @Override
    public Facility addFacility(Facility facility) {
        String sql = """
            INSERT INTO facilities (name, abbreviation, country_ID)
            VALUES (?, ?, ?)
            """;

        try (PreparedStatement pstmt = connection.prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {

            pstmt.setString(1, facility.getName());
            pstmt.setString(2, facility.getAbbreviation());
            pstmt.setInt(3, facility.getCountryID());

            pstmt.executeUpdate();

            try (ResultSet keys = pstmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return new Facility(
                            keys.getInt(1),
                            facility.getName(),
                            facility.getAbbreviation(),
                            facility.getCountryID()
                    );
                }
            }

            throw new SQLException("Failed to retrieve generated facility ID");

        } catch (SQLException e) {
            throw new IllegalArgumentException(
                    "Failed to add facility. model.Facility name or abbreviation already exists", e);
        }
    }

    /**
     * updates an existing facility in the database, the facilityID selects which row to overwrite
     *
     * @param facility
     * @return the final model.Facility entry representation in the database
     * @throws IllegalArgumentException when no facility with that id exists
     */
    @Override
    public Facility updateFacility(Facility facility) {
        String sql = """
            UPDATE facilities
            SET name = ?, abbreviation = ?, country_ID = ?
            WHERE facility_ID = ?
            """;

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {

            pstmt.setString(1, facility.getName());
            pstmt.setString(2, facility.getAbbreviation());
            pstmt.setInt(3, facility.getCountryID());
            pstmt.setInt(4, facility.getFacilityID());

            if (pstmt.executeUpdate() == 0) {
                throw new IllegalArgumentException("Facility does not exist.");
            }

            return facility;

        } catch (SQLException e) {
            throw new IllegalArgumentException(
                    "Failed to update facility. model.Facility name or abbreviation already exists", e);
        }
    }


    /**
     * add a model.Brief to the database, the briefID will be ignored and automatically assigned by the database
     *
     * @param brief
     * @return the final Bief entry representation in the database
     * @throws IllegalArgumentException when mission does not exist
     */
    @Override
    public Brief addBrief(Brief brief) {
        String sql = """
                INSERT INTO briefs (mission_ID, title, date, content)
                VALUES (?, ?, ?, ?)
                """;

        try (PreparedStatement pstmt = connection.prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {

            pstmt.setInt(1, brief.getMissionID());
            pstmt.setString(2, brief.getTitle());
            pstmt.setString(3, brief.getDate());
            pstmt.setString(4, brief.getContent());

            pstmt.executeUpdate();

            try (ResultSet keys = pstmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return new Brief(
                            keys.getInt(1),
                            brief.getMissionID(),
                            brief.getTitle(),
                            brief.getDate(),
                            brief.getContent()
                    );
                }
            }

            throw new SQLException("Failed to retrieve generated brief ID");

        } catch (SQLException e) {
            throw new IllegalArgumentException(
                    "Failed to add model.Brief. model.Mission may not exist", e);
        }
    }

    /**
     * updates an existing model.Brief in the database, the briefID selects which row to overwrite
     *
     * @param brief
     * @return the final Brief entry representation in the database
     * @throws IllegalArgumentException when no brief with that id exists, or the mission does not exist
     */
    @Override
    public Brief updateBrief(Brief brief) {
        String sql = """
            UPDATE briefs
            SET mission_ID = ?, title = ?, date = ?, content = ?
            WHERE brief_ID = ?
            """;

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {

            pstmt.setInt(1, brief.getMissionID());
            pstmt.setString(2, brief.getTitle());
            pstmt.setString(3, brief.getDate());
            pstmt.setString(4, brief.getContent());
            pstmt.setInt(5, brief.getBriefID());

            if (pstmt.executeUpdate() == 0) {
                throw new IllegalArgumentException("Brief does not exist.");
            }

            return brief;

        } catch (SQLException e) {
            throw new IllegalArgumentException(
                    "Failed to update model.Brief. model.Mission may not exist", e);
        }
    }



    /**
     * gets the list of logs from database
     *
     * @return {@code List<Log>}
     */
    @Override
    public List<LoggedAction> listLogs() {
        List<LoggedAction> logs = new ArrayList<>();

        String sql = """
                SELECT * FROM logs
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql);
             ResultSet results = statement.executeQuery()) {

            while (results.next()) {
                int userID = results.getInt("user_ID");
                User user = getUserByID(userID);

                logs.add(new LoggedAction(
//                        results.getInt("log_ID"),
                        results.getInt("action"),
                        user,
                        results.getString("time"),
                        results.getString("record")
                ));
            }

            return logs;

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to retrieve missions.", e);
        }
    }

    /**
     * return the list of logs for a given userID from the database
     *
     * @param userID user id of the desired user for users table in Database
     * @return {@code List<model.LoggedAction>}
     */
    @Override
    public List<LoggedAction> listLogs(int userID) {
        String sql = """
                SELECT * FROM logs WHERE user_ID = ?;
                """;

        List<LoggedAction> logs = new ArrayList<>();

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setInt(1, userID);

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    User user = getUserByID(userID);

                    logs.add(new LoggedAction(
//                        results.getInt("log_ID"),
                            rs.getInt("action"),
                            user,
                            rs.getString("time"),
                            rs.getString("record")
                    ));
                }

                return logs;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error retrieving user with ID: " + userID, e);
        }

    }

    /**
     * Adds a log to the database.
     *
     * @param log the log to add
     * @return the created model.LoggedAction
     * @throws IllegalArgumentException when the user may not exist in the database
     */
    @Override
    public LoggedAction addLog(LoggedAction log) {
        String sql = """
        INSERT INTO logs (user_ID, action, record, time)
        VALUES (?, ?, ?, ?)
        """;

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, log.getUser().getUserID());
            pstmt.setInt(2, log.getAction());
            pstmt.setString(3, log.getRecord());
            pstmt.setString(4, log.getDateTime());

            pstmt.executeUpdate();

            return log;

        } catch (SQLException e) {
            throw new IllegalArgumentException(
                    "Failed to add log. model.User may not exist", e);
        }
    }

    /**
     * get all users from database
     *
     * @return
     */
    @Override
    public List<User> listUsers() {
        List<User> users = new ArrayList<>();

        String sql = """
                SELECT * FROM users
                """;

        try (PreparedStatement stmt = connection.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                User user = new User(
                        rs.getInt("user_ID"),
                        rs.getString("username")
                );

                users.add(user);
            }

        } catch (SQLException e) {
            throw new RuntimeException("Error retrieving users from database", e);
        }

        return users;
    }

    /**
     * get the user from database with the given user_ID
     *
     * @param userID
     * @return model.User or null if it does not exist
     */
    @Override
    public User getUserByID(int userID) {
        String sql = """
                SELECT * FROM users WHERE user_ID = ?;
                """;

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setInt(1, userID);

            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return new User(
                            rs.getInt("user_ID"),
                            rs.getString("username")
                    );
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error retrieving user with ID: " + userID, e);
        }

        return null;
    }

    @Override
    public User getUserByName(String username) {
        String sql = """
                SELECT * FROM users WHERE username = ?;
                """;

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, username);

            try (ResultSet results = stmt.executeQuery()) {
                if (results.next()) {
                    return new User(
                            results.getInt("user_ID"),
                            username
                    );
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(
                    "Error retrieving user with username: " + username, e);
        }

        return null;
    }

    /**
     * Adds a user to the database.
     *
     * @param user the user to add
     * @return the created model.User with its generated ID
     * @throws IllegalArgumentException when the user may already exist
     */
    @Override
    public User addUser(User user) {
        String sql = """
        INSERT INTO users (username)
        VALUES (?)
        """;

        try (PreparedStatement pstmt = connection.prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setString(1, user.getUsername());
            pstmt.executeUpdate();

            try (ResultSet keys = pstmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return new User(
                            keys.getInt(1),
                            user.getUsername()
                    );
                }
            }

            throw new SQLException("Failed to retrieve generated user ID");

        } catch (SQLException e) {
            throw new IllegalArgumentException(
                    "Failed to add user. model.User may already exist.", e);
        }
    }

    /**
     * get a list of all missions in DB
     * @return {@code List<model.Mission>}
     */
    @Override
    public List<Mission> listMissions() {
        String sql = """
            SELECT * FROM missions
            """;

        List<Mission> missions = new ArrayList<>();

        try (PreparedStatement pstmt = connection.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {

            while (rs.next()) {
                Mission mission = new Mission(
                        rs.getInt("mission_ID"),
                        rs.getString("title"),
                        rs.getInt("facility_ID"),
                        rs.getString("status").equals("Active"),
                        Mission.Rules.valueOf(rs.getString("rules"))
                );

                missions.add(mission);
            }

        } catch (SQLException e) {
            throw new IllegalStateException("Failed to retrieve missions", e);
        }

        return missions;
    }

    /**
     * get the desired mission from DB based on its mission_ID
     * @param id id of the mission
     * @return the model.Mission object
     */
    @Override
    public Mission getMission(int id) {
        String sql = """
        SELECT mission_ID, title, facility_ID, status, rules
        FROM missions
        WHERE mission_ID = ?
        """;

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, id);

            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return new Mission(
                            rs.getInt("mission_ID"),
                            rs.getString("title"),
                            rs.getInt("facility_ID"),
                            rs.getString("status").equals("Active"),
                            Mission.Rules.valueOf(rs.getString("rules"))
                    );
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to retrieve mission with ID: " + id, e);
        }

        return null;
    }
    @Override
    public void assignAgentToMission(int agentID, int missionID) {
        String agentCheckSql = """
        SELECT status FROM agents WHERE agent_ID = ?
        """;

        String missionCheckSql = """
        SELECT status FROM missions WHERE mission_ID = ?
        """;

        String assignmentCheckSql = """
        SELECT 1 FROM mission_agents
        WHERE agent_ID = ? AND mission_ID = ?
        """;

        String insertSql = """
        INSERT INTO mission_agents (agent_ID, mission_ID)
        VALUES (?, ?)
        """;

        String historyInsertSql = """
        INSERT OR IGNORE INTO agents_missions_history (agent_ID, mission_ID)
        VALUES (?, ?)
        """;

        try {
            connection.setAutoCommit(false);

            // Check whether the agent exists and is active
            try (PreparedStatement pstmt = connection.prepareStatement(agentCheckSql)) {
                pstmt.setInt(1, agentID);

                try (ResultSet rs = pstmt.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Agent does not exist.");
                    }

                    if ("DEAD".equals(rs.getString("status"))) {
                        throw new IllegalArgumentException("Agent is dead.");
                    } else if (!"ACTIVE".equals(rs.getString("status"))) {
                        throw new IllegalArgumentException("Agent is not active.");
                    }
                }
            }

            // Check whether the mission exists and is active
            try (PreparedStatement pstmt = connection.prepareStatement(missionCheckSql)) {
                pstmt.setInt(1, missionID);

                try (ResultSet rs = pstmt.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Mission does not exist.");
                    }

                    if (!"Active".equals(rs.getString("status"))) {
                        throw new IllegalArgumentException("Mission is not active.");
                    }
                }
            }

            // Check whether the assignment already exists
            try (PreparedStatement pstmt = connection.prepareStatement(assignmentCheckSql)) {
                pstmt.setInt(1, agentID);
                pstmt.setInt(2, missionID);

                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        throw new IllegalArgumentException(
                                "Agent is already assigned to this mission.");
                    }
                }
            }

            // Insert the current assignment
            try (PreparedStatement pstmt = connection.prepareStatement(insertSql)) {
                pstmt.setInt(1, agentID);
                pstmt.setInt(2, missionID);
                pstmt.executeUpdate();
            }

            // Record the assignment in mission history
            try (PreparedStatement pstmt = connection.prepareStatement(historyInsertSql)) {
                pstmt.setInt(1, agentID);
                pstmt.setInt(2, missionID);
                pstmt.executeUpdate();
            }

            connection.commit();

        } catch (SQLException | RuntimeException e) {
            try {
                connection.rollback();
            } catch (SQLException rollbackException) {
                e.addSuppressed(rollbackException);
            }

            if (e instanceof IllegalArgumentException) {
                throw (IllegalArgumentException) e;
            }

            throw new IllegalStateException("Failed to assign agent to mission.", e);

        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException e) {
                throw new IllegalStateException(
                        "Failed to restore database auto-commit mode.", e);
            }
        }
    }

    @Override
    public void unassignAgentFromMission(int agentID, int missionID) {
        String checkSql = """
            SELECT 1 FROM mission_agents
            WHERE agent_ID = ? AND mission_ID = ?
            """;

        String deleteSql = """
            DELETE FROM mission_agents
            WHERE agent_ID = ? AND mission_ID = ?
            """;

        try {
            // Check whether the assignment exists
            try (PreparedStatement pstmt = connection.prepareStatement(checkSql)) {
                pstmt.setInt(1, agentID);
                pstmt.setInt(2, missionID);

                try (ResultSet rs = pstmt.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException(
                                "Agent is not assigned to this mission.");
                    }
                }
            }

            // Remove the assignment
            try (PreparedStatement pstmt = connection.prepareStatement(deleteSql)) {
                pstmt.setInt(1, agentID);
                pstmt.setInt(2, missionID);
                pstmt.executeUpdate();
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to unassign agent from mission.", e);
        }
    }

    @Override
    public List<Mission> listMissionsForAgent(int agentID) {
        String sql = """
            SELECT m.*
            FROM missions m
            JOIN mission_agents ma
                ON m.mission_ID = ma.mission_ID
            WHERE ma.agent_ID = ?
            """;

        List<Mission> missions = new ArrayList<>();

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, agentID);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Mission mission = new Mission(
                            rs.getInt("mission_ID"),
                            rs.getString("title"),
                            rs.getInt("facility_ID"),
                            rs.getString("status").equals("Active"),
                            Mission.Rules.valueOf(rs.getString("rules"))
                    );

                    missions.add(mission);
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to retrieve missions for agent: " + agentID, e);
        }

        return missions;
    }

    @Override
    public List<Agent> listAgentsForMission(int missionID) {
        String sql = """
            SELECT a.*
            FROM agents a
            JOIN mission_agents ma
                ON a.agent_ID = ma.agent_ID
            WHERE ma.mission_ID = ?
            """;

        List<Agent> agents = new ArrayList<>();

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, missionID);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Agent agent = new Agent(
                            rs.getInt("agent_ID"),
                            rs.getInt("facility_ID"),
                            rs.getString("name"),
                            rs.getString("date_of_birth"),
                            rs.getString("date_of_death"),
                            rs.getString("notes"),
                            Agent.Statuses.valueOf(rs.getString("status"))
                    );

                    agents.add(agent);
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to retrieve agents for mission: " + missionID, e);
        }

        return agents;
    }

    @Override
    public List<Brief> listBriefsForMission(int missionID) {
        String sql = """
            SELECT * FROM briefs
            WHERE mission_ID = ?
            """;

        List<Brief> briefs = new ArrayList<>();

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, missionID);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Brief brief = new Brief(
                            rs.getInt("brief_ID"),
                            rs.getInt("mission_ID"),
                            rs.getString("title"),
                            rs.getString("date"),
                            rs.getString("content")
                    );

                    briefs.add(brief);
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to retrieve briefs for mission: " + missionID, e);
        }

        return briefs;
    }

    @Override
    public Message addMessage(Message newMessage) {
        String sql = """
        INSERT INTO messages (sender_user_ID, recipient_agent_ID, content, read_status)
        VALUES (?, ?, ?, ?)
        """;

        try (PreparedStatement pstmt = connection.prepareStatement(
                sql,
                Statement.RETURN_GENERATED_KEYS)) {
            Message insertedMessage = null;
            Agent messageRecipient = newMessage.getRecipient();
            User messageSender = newMessage.getSender();
            pstmt.setInt(1, messageSender.getUserID());
            pstmt.setInt(2, messageRecipient.getAgentID());
            pstmt.setString(3, newMessage.getMessageContent());
            pstmt.setInt(4, (newMessage.isRead() ? 1 : 0));

            if (pstmt.executeUpdate() == 1) {
                ResultSet rs = pstmt.getGeneratedKeys();
                if (rs.next()) {
                    insertedMessage = new Message(
                            rs.getInt(1),
                            messageSender,
                            messageRecipient,
                            newMessage.getMessageContent(),
                            newMessage.isRead()
                    );
                }
            }

            return insertedMessage;

        } catch (SQLException e) {
            throw new IllegalArgumentException(
                    "Unable to create message", e);
        }
    }

    @Override
    public Message updateMessage(Message newMessage) {
        String sql = """
            UPDATE messages
            SET content = ?, read_status = ?
            WHERE message_ID = ?
        """;

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, newMessage.getMessageContent());
            pstmt.setInt(2, (newMessage.isRead() ? 1 : 0));
            pstmt.setInt(3, newMessage.getMessageID());

            if (pstmt.executeUpdate() != 1) {
                throw new IllegalArgumentException(
                        "The provided message is not in the database"
                );
            }

            return newMessage;
        } catch (SQLException e){
            throw new IllegalStateException("Failed to update provided message", e);
        }
    }

    @Override
    public List<Message> listMessagesForAgent(Agent recipient) {
        String sql = """
                SELECT * FROM messages
                WHERE recipient_agent_ID = ?
            """;

        List<Message> messages = new ArrayList<>();

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, recipient.getAgentID());

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Boolean messageRead = false;
                    if (rs.getInt("read_status") == 1) {
                        messageRead = true;
                    }

                    Message currMessage = new Message(
                            rs.getInt("message_ID"),
                            getUserByID(rs.getInt("sender_user_ID")),
                            getAgentByID(rs.getInt("recipient_agent_ID")),
                            rs.getString("content"),
                            messageRead
                    );

                    messages.add(currMessage);
                }
            }
        }
        catch (SQLException e) {
            throw new IllegalStateException("Failed to retrieve messages", e);
        }

        return messages;

    }



    @Override
    public Country addCountry(Country country) {
        String sql = """
            INSERT INTO countries (name)
            VALUES (?)
            """;

        try (PreparedStatement pstmt = connection.prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {

            pstmt.setString(1, country.getName());

            pstmt.executeUpdate();

            try (ResultSet keys = pstmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return new Country(
                            keys.getInt(1),
                            country.getName()
                    );
                }
            }

            throw new SQLException("Failed to retrieve generated country ID");

        } catch (SQLException e) {
            throw new IllegalArgumentException(
                    "Failed to add country. Country name may already exist.", e);
        }
    }

    @Override
    public Country getCountry(int countryID) {
        String sql = """
            SELECT country_ID, name
            FROM countries
            WHERE country_ID = ?
            """;

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, countryID);

            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return new Country(
                            rs.getInt("country_ID"),
                            rs.getString("name")
                    );
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to retrieve country with ID: " + countryID, e);
        }

        return null;
    }

    @Override
    public List<Country> listCountries() {
        String sql = """
            SELECT country_ID, name
            FROM countries
            ORDER BY name
            """;

        List<Country> countries = new ArrayList<>();

        try (PreparedStatement pstmt = connection.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {

            while (rs.next()) {
                Country country = new Country(
                        rs.getInt("country_ID"),
                        rs.getString("name")
                );

                countries.add(country);
            }

        } catch (SQLException e) {
            throw new IllegalStateException("Failed to retrieve countries", e);
        }

        return countries;
    }

    @Override
    public Country updateCountry(Country country) {
        String sql = """
            UPDATE countries
            SET name = ?
            WHERE country_ID = ?
            """;

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {

            pstmt.setString(1, country.getName());
            pstmt.setInt(2, country.getCountryID());

            if (pstmt.executeUpdate() == 0) {
                throw new IllegalArgumentException("Country does not exist.");
            }

            return country;

        } catch (SQLException e) {
            throw new IllegalArgumentException(
                    "Failed to update country. Country name may already exist.", e);
        }
    }

    @Override
    public List<Facility> listFacilitiesForCountry(int countryID) {
        String sql = """
            SELECT facility_ID, name, abbreviation, country_ID
            FROM facilities
            WHERE country_ID = ?
            """;

        List<Facility> facilities = new ArrayList<>();

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, countryID);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Facility facility = new Facility(
                            rs.getInt("facility_ID"),
                            rs.getString("name"),
                            rs.getString("abbreviation"),
                            rs.getInt("country_ID")
                    );

                    facilities.add(facility);
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to retrieve facilities for country ID: " + countryID, e);
        }

        return facilities;
    }

    @Override
    public List<Agent> listAgentsForFacility(int facilityID) {
        String sql = """
        SELECT *
        FROM agents
        WHERE facility_ID = ?
        """;

        List<Agent> agents = new ArrayList<>();

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, facilityID);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Agent agent = new Agent(
                            rs.getInt("agent_ID"),
                            rs.getInt("facility_ID"),
                            rs.getString("name"),
                            rs.getString("date_of_birth"),
                            rs.getString("date_of_death"),
                            rs.getString("notes"),
                            Agent.Statuses.valueOf(rs.getString("status"))
                    );

                    agents.add(agent);
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to retrieve agents for facility: " + facilityID, e);
        }

        return agents;
    }

    @Override
    public List<Mission> listMissionsForFacility(int facilityID) {
        String sql = """
        SELECT *
        FROM missions
        WHERE facility_ID = ?
        """;

        List<Mission> missions = new ArrayList<>();

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, facilityID);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Mission mission = new Mission(
                            rs.getInt("mission_ID"),
                            rs.getString("title"),
                            rs.getInt("facility_ID"),
                            rs.getString("status").equals("Active"),
                            Mission.Rules.valueOf(rs.getString("rules"))
                    );

                    missions.add(mission);
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to retrieve missions for facility: " + facilityID, e);
        }

        return missions;
    }

    @Override
    public List<Mission> listMissionHistoryForAgent(int agentID) {
        String sql = """
        SELECT m.*
        FROM missions m
        JOIN agents_missions_history amh
            ON m.mission_ID = amh.mission_ID
        WHERE amh.agent_ID = ?
        """;

        List<Mission> missions = new ArrayList<>();

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, agentID);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Mission mission = new Mission(
                            rs.getInt("mission_ID"),
                            rs.getString("title"),
                            rs.getInt("facility_ID"),
                            rs.getString("status").equals("Active"),
                            Mission.Rules.valueOf(rs.getString("rules"))
                    );

                    missions.add(mission);
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to retrieve mission history for agent: " + agentID, e);
        }

        return missions;
    }


}