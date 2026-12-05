package com.parikshahub.applicationservice.candidate;

/** Plain data holder for one row in app.candidates - no JPA, no Lombok. */
public class Candidate {

    private Long id;
    private String fullName;
    private String email;
    private String phone;
    private String districtPreference;
    private boolean accessibilityNeeds;

    public Candidate() {
    }

    public Candidate(Long id, String fullName, String email, String phone,
                      String districtPreference, boolean accessibilityNeeds) {
        this.id = id;
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.districtPreference = districtPreference;
        this.accessibilityNeeds = accessibilityNeeds;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getDistrictPreference() {
        return districtPreference;
    }

    public void setDistrictPreference(String districtPreference) {
        this.districtPreference = districtPreference;
    }

    public boolean isAccessibilityNeeds() {
        return accessibilityNeeds;
    }

    public void setAccessibilityNeeds(boolean accessibilityNeeds) {
        this.accessibilityNeeds = accessibilityNeeds;
    }
}
