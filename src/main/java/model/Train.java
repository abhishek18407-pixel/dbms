package model;

public class Train {
    private int trainId;
    private String trainNumber;
    private String trainName;
    private String trainType;
    private boolean active;

    // Aggregated summary fields from train_routes & coaches
    private Integer sourceStationId;
    private String sourceCode;
    private String sourceStation;
    private Integer destinationStationId;
    private String destinationCode;
    private String destinationStation;
    private String departureTime;
    private String arrivalTime;
    private int totalSeats;

    public Train() {}

    public Train(int trainId, String trainNumber, String trainName, String trainType, boolean active) {
        this.trainId = trainId;
        this.trainNumber = trainNumber;
        this.trainName = trainName;
        this.trainType = trainType;
        this.active = active;
    }

    public int getTrainId() { return trainId; }
    public void setTrainId(int trainId) { this.trainId = trainId; }
    public String getTrainNumber() { return trainNumber; }
    public void setTrainNumber(String trainNumber) { this.trainNumber = trainNumber; }
    public String getTrainName() { return trainName; }
    public void setTrainName(String trainName) { this.trainName = trainName; }
    public String getTrainType() { return trainType; }
    public void setTrainType(String trainType) { this.trainType = trainType; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Integer getSourceStationId() { return sourceStationId; }
    public void setSourceStationId(Integer sourceStationId) { this.sourceStationId = sourceStationId; }
    public String getSourceCode() { return sourceCode; }
    public void setSourceCode(String sourceCode) { this.sourceCode = sourceCode; }
    public String getSourceStation() { return sourceStation; }
    public void setSourceStation(String sourceStation) { this.sourceStation = sourceStation; }
    public Integer getDestinationStationId() { return destinationStationId; }
    public void setDestinationStationId(Integer destinationStationId) { this.destinationStationId = destinationStationId; }
    public String getDestinationCode() { return destinationCode; }
    public void setDestinationCode(String destinationCode) { this.destinationCode = destinationCode; }
    public String getDestinationStation() { return destinationStation; }
    public void setDestinationStation(String destinationStation) { this.destinationStation = destinationStation; }
    public String getDepartureTime() { return departureTime; }
    public void setDepartureTime(String departureTime) { this.departureTime = departureTime; }
    public String getArrivalTime() { return arrivalTime; }
    public void setArrivalTime(String arrivalTime) { this.arrivalTime = arrivalTime; }
    public int getTotalSeats() { return totalSeats; }
    public void setTotalSeats(int totalSeats) { this.totalSeats = totalSeats; }
}
