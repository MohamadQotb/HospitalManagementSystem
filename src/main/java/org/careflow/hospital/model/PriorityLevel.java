// PriorityLevel.java
package org.careflow.hospital.model;

public enum PriorityLevel {
    NORMAL(1), HIGH(2), URGENT(3);

    private final int weight;
    PriorityLevel(int weight) { this.weight = weight; }
    public int getWeight() { return weight; }
}