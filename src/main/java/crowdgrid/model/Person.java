package crowdgrid.model;

/** Unit 1: abstract class. Every person has an id, a name and a waiting-list score. */
public abstract class Person {
    protected final String id;
    protected String name;

    protected Person(String id, String name) {
        this.id = id;
        this.name = name == null ? "" : name.trim();
    }

    public String getId() { return id; }
    public String getName() { return name; }

    /** Allows the student to correct the display name on their profile. */
    public void setName(String name) {
        if (name != null && !name.isBlank()) this.name = name.trim();
    }

    public abstract String role();            // each subclass says what it is
    public abstract double priorityScore();   // each subclass decides its own priority
}
