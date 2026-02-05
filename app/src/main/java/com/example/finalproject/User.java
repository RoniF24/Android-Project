package com.example.finalproject;

public class User {
    public String uid;
    public String fullName;
    public String email;
    public String phone;
    public String gender;

    public String photoUrl;
    public boolean isManager;


    public User() {}

    public User(String uid, String fullName, String email, String phone, String gender, boolean isManager) {
        this.uid = uid;
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.gender = gender;
        this.isManager = isManager;
    }
    public String getPhotoUrl() { return photoUrl; }
    public void setPhotoUrl(String photoUrl) { this.photoUrl = photoUrl; }
}