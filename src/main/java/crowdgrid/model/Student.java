package crowdgrid.model;

import crowdgrid.exception.InvalidProfileException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Unit 1: inheritance. A Student is a Person with year, CGPA, schedule,
 * optional club memberships, contact details and a custom priority score organisers can set.
 */
public class Student extends Person {
    private int year;
    private double cgpa;
    private String branch = "CSE";
    private String email = "";
    private String phone = "";
    private final List<Event> schedule = new ArrayList<>();
    private final Set<String> clubs = new HashSet<>();
    private double customPriority = 0;   // for CUSTOM criterion

    public Student(String id, String name, int year, double cgpa) {
        super(id, name);
        this.year = year;
        this.cgpa = cgpa;
    }

    public Student(String id, String name, int year, double cgpa, String branch) {
        this(id, name, year, cgpa);
        if (branch != null && !branch.isBlank()) this.branch = branch;
    }

    public String getBranch() { return branch; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }

    public void setEmail(String email) {
        this.email = email == null ? "" : email.trim();
    }

    public void setPhone(String phone) {
        this.phone = phone == null ? "" : phone.trim();
    }

    /**
     * Validates first, then changes the details, so a bad value never half-updates the student.
     * Name, email and phone are optional extras the student can fill in.
     */
    public void updateProfile(String newName, int newYear, double newCgpa, String newBranch,
                              String newEmail, String newPhone) throws InvalidProfileException {
        if (newName == null || newName.isBlank()) throw new InvalidProfileException("Name cannot be empty");
        if (newYear < 1 || newYear > 4) throw new InvalidProfileException("Year must be between 1 and 4");
        if (Double.isNaN(newCgpa) || newCgpa < 0 || newCgpa > 10) throw new InvalidProfileException("CGPA must be between 0 and 10");
        if (newBranch == null || newBranch.isBlank()) throw new InvalidProfileException("Please choose a branch");
        if (newEmail != null && !newEmail.isBlank() && !newEmail.contains("@"))
            throw new InvalidProfileException("Email should look like name@college.edu");
        setName(newName);
        this.year = newYear;
        this.cgpa = newCgpa;
        this.branch = newBranch;
        setEmail(newEmail);
        setPhone(newPhone);
    }

    /** Kept for older call sites that only touch academic fields. */
    public void updateProfile(int newYear, double newCgpa, String newBranch) throws InvalidProfileException {
        updateProfile(getName(), newYear, newCgpa, newBranch, email, phone);
    }

    public int getYear() { return year; }
    public double getCgpa() { return cgpa; }
    public List<Event> getSchedule() { return schedule; }

    public Set<String> getClubs() { return Collections.unmodifiableSet(clubs); }
    public void addClub(String club) { if (club != null && !club.isBlank()) clubs.add(club.trim()); }
    public void setClubs(Set<String> c) {
        clubs.clear();
        if (c != null) clubs.addAll(c);
    }
    public boolean isMemberOf(String club) {
        return club != null && clubs.contains(club);
    }

    public double getCustomPriority() { return customPriority; }
    public void setCustomPriority(double v) { this.customPriority = v; }

    @Override public String role() { return "Student"; }

    /**
     * Kept for SelfTest / older call sites.
     * Prefer PriorityPolicy when ranking a waiting list.
     */
    @Override public double priorityScore() { return year * 10 + cgpa; }

    @Override public String toString() {
        return name + " (" + id + ", Year " + year + ", CGPA " + cgpa + ")";
    }
}
