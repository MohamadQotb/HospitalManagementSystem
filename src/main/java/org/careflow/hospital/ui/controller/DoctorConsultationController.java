package org.careflow.hospital.ui.controller;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.facade.HospitalFacade;
import org.careflow.hospital.model.Appointment;
import org.careflow.hospital.model.AppointmentStatus;
import org.careflow.hospital.model.Consultation;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.Medication;
import org.careflow.hospital.model.Patient;
import org.careflow.hospital.model.PrescriptionItem;
import org.careflow.hospital.model.User;
import org.careflow.hospital.model.VitalSigns;
import org.careflow.hospital.service.clinical.ConsultationBuilder;
import org.careflow.hospital.ui.util.DisplayLookup;
import org.careflow.hospital.ui.util.LabTestCatalog;
import org.careflow.hospital.ui.util.UiDialogs;
import org.careflow.hospital.ui.util.UiErrorHandler;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Controller for the Doctor Consultation Workspace: patient summary & allergy alert,
 * vital signs, symptoms/diagnosis/notes, lab test picker (catalog + custom),
 * prescription builder with stock badges, medical history side panel, and visit completion.
 */
public class DoctorConsultationController {
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    @FXML private VBox emptyStatePane;
    @FXML private Label emptyStateBadgeLabel;
    @FXML private Label emptyStateTitleLabel;
    @FXML private Label emptyStateMessageLabel;
    @FXML private VBox activePickerBox;
    @FXML private ComboBox<Appointment> activeAppointmentCombo;
    @FXML private Button emptyBackButton;

    @FXML private VBox workspacePane;
    @FXML private Label patientNameLabel;
    @FXML private Label patientIdBadge;
    @FXML private Label visitStatusBadge;
    @FXML private Label patientMetaLabel;
    @FXML private Label appointmentMetaLabel;
    @FXML private Label allergyBannerLabel;
    @FXML private Label errorBannerLabel;

    @FXML private TextField bloodPressureField;
    @FXML private TextField heartRateField;
    @FXML private TextField temperatureField;
    @FXML private TextField oxygenSaturationField;
    @FXML private TextArea symptomsArea;
    @FXML private TextField diagnosisField;
    @FXML private TextArea clinicalNotesArea;

    @FXML private Label labSubtotalLabel;
    @FXML private VBox catalogTestsContainer;
    @FXML private TextField customTestNameField;
    @FXML private TextField customTestPriceField;
    @FXML private VBox customTestsContainer;

    @FXML private Label rxCountBadge;
    @FXML private Label selectedMedStockBadge;
    @FXML private ComboBox<Medication> medicationCombo;
    @FXML private TextField dosageField;
    @FXML private TextField frequencyField;
    @FXML private TextField durationField;
    @FXML private TextField quantityField;
    @FXML private TextField instructionsField;
    @FXML private TableView<PrescriptionItem> rxTable;
    @FXML private TableColumn<PrescriptionItem, String> rxMedCol;
    @FXML private TableColumn<PrescriptionItem, String> rxDosageCol;
    @FXML private TableColumn<PrescriptionItem, String> rxFreqCol;
    @FXML private TableColumn<PrescriptionItem, String> rxDaysCol;
    @FXML private TableColumn<PrescriptionItem, String> rxQtyCol;
    @FXML private TableColumn<PrescriptionItem, String> rxInstructionsCol;
    @FXML private TableColumn<PrescriptionItem, PrescriptionItem> rxActionCol;

    @FXML private Label historyCountBadge;
    @FXML private VBox historyContainer;

    @FXML private Label footerFeeLabel;
    @FXML private Label footerLabLabel;
    @FXML private Label footerRxLabel;
    @FXML private Label footerTotalLabel;
    @FXML private Button completeButton;

    private MainLayoutController mainLayout;
    private HospitalFacade facade;
    private DisplayLookup displayLookup;

    private Doctor currentDoctor;
    private Appointment currentAppointment;
    private Patient currentPatient;

    private final Map<String, CheckBox> catalogCheckboxes = new LinkedHashMap<>();
    private final Map<String, Double> customLabTests = new LinkedHashMap<>();
    private final List<PrescriptionItem> rxItems = new ArrayList<>();

    @FXML
    private void initialize() {
        UiDialogs.clearBanner(errorBannerLabel);
        buildCatalogLabTestCheckboxes();
        configureMedicationCombo();
        configureRxTable();
        configureActiveAppointmentCombo();
    }

    public void init(MainLayoutController mainLayout, String appointmentId) {
        this.mainLayout = Objects.requireNonNull(mainLayout, "MainLayoutController must not be null.");
        this.facade = mainLayout.getAppContext().getFacade();
        this.displayLookup = mainLayout.getDisplayLookup();

        User currentUser = mainLayout.getCurrentUser();
        try {
            this.currentDoctor = facade.getDoctorService().getDoctorByUserId(currentUser.getId());
        } catch (InvalidOperationException e) {
            showEmptyState("PROFILE NOT LINKED", "badge-warning",
                    "No Doctor Profile Found",
                    "Your user account is not linked to a Doctor profile. Please contact an administrator.",
                    List.of());
            return;
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Doctor Profile", e);
            return;
        }

        if (appointmentId == null || appointmentId.isBlank()) {
            List<Appointment> inProgress = facade.getAppointmentService().getAllAppointments().stream()
                    .filter(a -> currentDoctor.getId().equals(a.getDoctorId())
                            && a.getStatus() == AppointmentStatus.IN_PROGRESS)
                    .toList();
            if (inProgress.isEmpty()) {
                showEmptyState("NO ACTIVE VISIT", "badge-teal",
                        "No In-Progress Consultations",
                        "Start a visit from My Schedule for a checked-in patient to open the Consultation Workspace.",
                        List.of());
            } else {
                showEmptyState("SELECT VISIT", "badge-info",
                        "Resume an Active Consultation",
                        "Choose one of your in-progress appointments below, or return to My Schedule.",
                        inProgress);
            }
            return;
        }

        loadWorkspace(appointmentId);
    }

    private void showEmptyState(String badgeText,
                                String badgeClass,
                                String title,
                                String message,
                                List<Appointment> inProgress) {
        workspacePane.setVisible(false);
        workspacePane.setManaged(false);
        emptyStatePane.setVisible(true);
        emptyStatePane.setManaged(true);

        emptyStateBadgeLabel.setText(badgeText);
        emptyStateBadgeLabel.getStyleClass().setAll("badge", badgeClass);
        emptyStateTitleLabel.setText(title);
        emptyStateMessageLabel.setText(message);

        boolean hasOptions = inProgress != null && !inProgress.isEmpty();
        activePickerBox.setVisible(hasOptions);
        activePickerBox.setManaged(hasOptions);
        if (hasOptions) {
            activeAppointmentCombo.setItems(FXCollections.observableArrayList(inProgress));
            activeAppointmentCombo.getSelectionModel().selectFirst();
        }
    }

    private void loadWorkspace(String appointmentId) {
        try {
            Appointment apt = facade.getAppointmentService().getAppointmentById(appointmentId);
            if (!currentDoctor.getId().equals(apt.getDoctorId())) {
                throw new InvalidOperationException("This appointment does not belong to the signed-in doctor.");
            }
            if (apt.getStatus() != AppointmentStatus.IN_PROGRESS) {
                throw new InvalidOperationException(
                        "Only IN_PROGRESS appointments can be edited in the Consultation Workspace (current: "
                                + UiDialogs.formatEnumLabel(apt.getStatus()) + ")."
                );
            }
            Patient patient = facade.getPatientService().getPatientById(apt.getPatientId());

            this.currentAppointment = apt;
            this.currentPatient = patient;

            emptyStatePane.setVisible(false);
            emptyStatePane.setManaged(false);
            workspacePane.setVisible(true);
            workspacePane.setManaged(true);

            populatePatientHeader(patient, apt);
            loadMedications();
            loadMedicalHistory(patient.getId());
            refreshRxTable();
            updateTotalsPreview();
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Open Consultation", e);
            showEmptyState("UNAVAILABLE", "badge-warning",
                    "Consultation Unavailable",
                    UiErrorHandler.formatMessage(e),
                    List.of());
        }
    }

    private void populatePatientHeader(Patient patient, Appointment apt) {
        patientNameLabel.setText(safeText(patient.getFullName()));
        patientIdBadge.setText(safeText(patient.getId()));
        visitStatusBadge.setText(UiDialogs.formatEnumLabel(apt.getStatus()));
        visitStatusBadge.getStyleClass().setAll("badge", "status-in-progress");

        List<String> metaParts = new ArrayList<>();
        metaParts.add("Age: " + patient.getAge() + " yrs");
        if (patient.getDateOfBirth() != null) {
            metaParts.add("DOB: " + patient.getDateOfBirth());
        }
        if (patient.getPhone() != null && !patient.getPhone().isBlank()) {
            metaParts.add("Phone: " + patient.getPhone().trim());
        }
        if (patient.getEmergencyContact() != null && !patient.getEmergencyContact().isBlank()) {
            metaParts.add("Emergency: " + patient.getEmergencyContact().trim());
        }
        patientMetaLabel.setText(String.join("   •   ", metaParts));

        String datePart = apt.getDate() != null ? apt.getDate().toString() : "—";
        String timePart = apt.getTimeSlot() != null ? apt.getTimeSlot().format(TIME_FORMAT) : "—";
        appointmentMetaLabel.setText(datePart + " " + timePart + "  •  " + formatCurrency(currentDoctor.getConsultationFee()));

        // Prominent Allergy Warning Banner
        if (hasMeaningfulAllergies(patient.getAllergies())) {
            allergyBannerLabel.setText("ALLERGY ALERT: " + patient.getAllergies().trim());
            allergyBannerLabel.setVisible(true);
            allergyBannerLabel.setManaged(true);
        } else {
            allergyBannerLabel.setVisible(false);
            allergyBannerLabel.setManaged(false);
        }
    }

    private void loadMedications() {
        try {
            List<Medication> meds = new ArrayList<>(facade.getPharmacyService().getAllMedications());
            meds.sort((a, b) -> safeText(a.getName()).compareToIgnoreCase(safeText(b.getName())));
            medicationCombo.setItems(FXCollections.observableArrayList(meds));
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Medications", e);
        }
    }

    private void loadMedicalHistory(String patientId) {
        historyContainer.getChildren().clear();
        try {
            List<Consultation> history = facade.getClinicalService().getPatientMedicalHistory(patientId);
            historyCountBadge.setText(history.size() + (history.size() == 1 ? " visit" : " visits"));

            if (history.isEmpty()) {
                Label empty = new Label("No previous consultations recorded for this patient.");
                empty.getStyleClass().add("muted-text");
                empty.setWrapText(true);
                historyContainer.getChildren().add(empty);
                return;
            }

            Map<String, String> doctorNames = displayLookup.doctorNameMap();
            for (Consultation con : history) {
                historyContainer.getChildren().add(createHistoryCard(con, doctorNames));
            }
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Load Medical History", e);
        }
    }

    private VBox createHistoryCard(Consultation con, Map<String, String> doctorNames) {
        VBox card = new VBox(5);
        card.setStyle("-fx-background-color: #F8FAFC; -fx-border-color: #E2E8F0; "
                + "-fx-border-radius: 8; -fx-background-radius: 8; -fx-padding: 10 12 10 12;");

        String dateStr = con.getConsultationDate() != null
                ? con.getConsultationDate().format(DATE_TIME_FORMAT)
                : "Unknown date";
        String doctorStr = doctorNames.getOrDefault(con.getDoctorId(), safeText(con.getDoctorId()));

        HBox topRow = new HBox(8);
        topRow.setAlignment(Pos.CENTER_LEFT);
        Label dateLbl = new Label(dateStr);
        dateLbl.getStyleClass().add("field-label");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label docLbl = new Label(doctorStr);
        docLbl.getStyleClass().add("muted-text");
        topRow.getChildren().addAll(dateLbl, spacer, docLbl);

        Label diagLbl = new Label("Dx: " + safeText(con.getDiagnosis()));
        diagLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #0F172A; -fx-font-size: 12.5px;");
        diagLbl.setWrapText(true);
        card.getChildren().addAll(topRow, diagLbl);

        if (con.getSymptoms() != null && !con.getSymptoms().isBlank()) {
            Label symLbl = new Label("Symptoms: " + con.getSymptoms().trim());
            symLbl.getStyleClass().add("muted-text");
            symLbl.setWrapText(true);
            card.getChildren().add(symLbl);
        }

        if (con.getVitalSigns() != null) {
            VitalSigns v = con.getVitalSigns();
            Label vitalsLbl = new Label(String.format(
                    "Vitals: BP %s | HR %d bpm | Temp %.1f°C | SpO₂ %d%%",
                    safeText(v.getBloodPressure()), v.getHeartRate(), v.getTemperature(), v.getOxygenSaturation()
            ));
            vitalsLbl.getStyleClass().add("muted-text");
            vitalsLbl.setWrapText(true);
            card.getChildren().add(vitalsLbl);
        }

        if (con.getRequestedTests() != null && !con.getRequestedTests().isEmpty()) {
            Label testsLbl = new Label("Tests: " + String.join(", ", con.getRequestedTests()));
            testsLbl.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #0F766E;");
            testsLbl.setWrapText(true);
            card.getChildren().add(testsLbl);
        }

        if (con.getClinicalNotes() != null && !con.getClinicalNotes().isBlank()) {
            Label notesLbl = new Label("Notes: " + con.getClinicalNotes().trim());
            notesLbl.getStyleClass().add("muted-text");
            notesLbl.setWrapText(true);
            card.getChildren().add(notesLbl);
        }

        return card;
    }

    private void buildCatalogLabTestCheckboxes() {
        catalogTestsContainer.getChildren().clear();
        catalogCheckboxes.clear();

        for (Map.Entry<String, Double> entry : LabTestCatalog.getAllTests().entrySet()) {
            String testName = entry.getKey();
            double price = entry.getValue();

            CheckBox cb = new CheckBox(testName + " (" + formatCurrency(price) + ")");
            cb.setWrapText(true);
            cb.setMaxWidth(Double.MAX_VALUE);
            cb.setMinHeight(Region.USE_PREF_SIZE);
            cb.setStyle("-fx-text-fill: #0F172A;");
            cb.selectedProperty().addListener((obs, oldVal, newVal) -> updateTotalsPreview());

            HBox row = new HBox(8, cb);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("lab-test-row");
            HBox.setHgrow(cb, Priority.ALWAYS);

            catalogCheckboxes.put(testName, cb);
            catalogTestsContainer.getChildren().add(row);
        }
    }

    @FXML
    private void handleAddCustomTest() {
        UiDialogs.clearBanner(errorBannerLabel);

        String testName = customTestNameField.getText() != null ? customTestNameField.getText().trim() : "";
        String priceText = customTestPriceField.getText() != null ? customTestPriceField.getText().trim() : "";

        if (testName.isEmpty()) {
            UiDialogs.markFieldError(customTestNameField, true);
            UiErrorHandler.showInlineError(errorBannerLabel, "Enter a custom lab test name.");
            customTestNameField.requestFocus();
            return;
        }
        UiDialogs.markFieldError(customTestNameField, false);

        double price;
        try {
            price = Double.parseDouble(priceText);
            if (Double.isNaN(price) || Double.isInfinite(price) || price < 0.0) {
                throw new NumberFormatException("negative");
            }
        } catch (NumberFormatException e) {
            UiDialogs.markFieldError(customTestPriceField, true);
            UiErrorHandler.showInlineError(errorBannerLabel, "Custom test price must be a valid non-negative number.");
            customTestPriceField.requestFocus();
            return;
        }
        UiDialogs.markFieldError(customTestPriceField, false);

        if (catalogCheckboxes.containsKey(testName) || customLabTests.containsKey(testName)) {
            UiErrorHandler.showInlineError(errorBannerLabel, "Lab test \"" + testName + "\" is already listed.");
            return;
        }

        customLabTests.put(testName, price);
        customTestNameField.clear();
        customTestPriceField.clear();
        rebuildCustomTestsList();
        updateTotalsPreview();
    }

    private void rebuildCustomTestsList() {
        customTestsContainer.getChildren().clear();
        for (Map.Entry<String, Double> entry : customLabTests.entrySet()) {
            String name = entry.getKey();
            double price = entry.getValue();

            HBox row = new HBox(8);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setStyle("-fx-background-color: #F0FDFA; -fx-border-color: #99F6E4; "
                    + "-fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 6 10 6 10;");

            Label lbl = new Label(name + "  —  " + formatCurrency(price));
            lbl.getStyleClass().add("field-label");
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);

            Button removeBtn = new Button("Remove");
            removeBtn.getStyleClass().setAll("button", "btn-danger-outline", "btn-sm");
            removeBtn.setOnAction(e -> {
                customLabTests.remove(name);
                rebuildCustomTestsList();
                updateTotalsPreview();
            });

            row.getChildren().addAll(lbl, spacer, removeBtn);
            customTestsContainer.getChildren().add(row);
        }
    }

    @FXML
    private void handleAddPrescriptionItem() {
        UiDialogs.clearBanner(errorBannerLabel);

        Medication med = medicationCombo.getValue();
        if (med == null) {
            UiErrorHandler.showInlineError(errorBannerLabel, "Please select a medication from the catalog.");
            medicationCombo.requestFocus();
            return;
        }
        String dosage = dosageField.getText() != null ? dosageField.getText().trim() : "";
        if (dosage.isEmpty()) {
            UiDialogs.markFieldError(dosageField, true);
            UiErrorHandler.showInlineError(errorBannerLabel, "Dosage is required.");
            dosageField.requestFocus();
            return;
        }
        UiDialogs.markFieldError(dosageField, false);

        String frequency = frequencyField.getText() != null ? frequencyField.getText().trim() : "";
        if (frequency.isEmpty()) {
            UiDialogs.markFieldError(frequencyField, true);
            UiErrorHandler.showInlineError(errorBannerLabel, "Frequency is required.");
            frequencyField.requestFocus();
            return;
        }
        UiDialogs.markFieldError(frequencyField, false);

        int days;
        try {
            days = Integer.parseInt(durationField.getText() != null ? durationField.getText().trim() : "");
            if (days <= 0) {
                throw new NumberFormatException("non-positive");
            }
        } catch (NumberFormatException e) {
            UiDialogs.markFieldError(durationField, true);
            UiErrorHandler.showInlineError(errorBannerLabel, "Duration (days) must be a positive whole number.");
            durationField.requestFocus();
            return;
        }
        UiDialogs.markFieldError(durationField, false);

        int qty;
        try {
            qty = Integer.parseInt(quantityField.getText() != null ? quantityField.getText().trim() : "");
            if (qty <= 0) {
                throw new NumberFormatException("non-positive");
            }
        } catch (NumberFormatException e) {
            UiDialogs.markFieldError(quantityField, true);
            UiErrorHandler.showInlineError(errorBannerLabel, "Quantity must be a positive whole number.");
            quantityField.requestFocus();
            return;
        }
        UiDialogs.markFieldError(quantityField, false);

        String instructions = instructionsField.getText() != null ? instructionsField.getText().trim() : "";

        rxItems.add(new PrescriptionItem(
                med.getId(),
                safeText(med.getName()),
                dosage,
                frequency,
                days,
                qty,
                instructions
        ));

        dosageField.clear();
        frequencyField.clear();
        durationField.clear();
        quantityField.clear();
        instructionsField.clear();

        refreshRxTable();
        updateTotalsPreview();
    }

    @FXML
    private void handleCompleteVisit() {
        if (facade == null || currentAppointment == null || currentDoctor == null || currentPatient == null) {
            return;
        }
        UiDialogs.clearBanner(errorBannerLabel);

        // 1. Validate Diagnosis
        String diagnosis = diagnosisField.getText() != null ? diagnosisField.getText().trim() : "";
        if (diagnosis.isEmpty()) {
            UiDialogs.markFieldError(diagnosisField, true);
            UiErrorHandler.showInlineError(errorBannerLabel, "Diagnosis is required before completing the visit.");
            diagnosisField.requestFocus();
            return;
        }
        UiDialogs.markFieldError(diagnosisField, false);

        // 2. Parse & validate optional VitalSigns (all 4 or none)
        VitalSigns vitals;
        try {
            vitals = parseVitalSigns();
        } catch (IllegalArgumentException e) {
            UiErrorHandler.showInlineError(errorBannerLabel, e.getMessage());
            return;
        }

        // 3. Collect selected lab tests & prices
        Map<String, Double> labPrices = collectSelectedLabTests();
        List<String> requestedTests = new ArrayList<>(labPrices.keySet());
        double labTotal = labPrices.values().stream().mapToDouble(Double::doubleValue).sum();
        double fee = currentDoctor.getConsultationFee();
        double estTotal = fee + labTotal;

        // 4. Confirm summary dialog
        String summary = "Patient: " + safeText(currentPatient.getFullName())
                + "\nDiagnosis: " + diagnosis
                + "\n\nConsultation Fee: " + formatCurrency(fee)
                + "\nLab Tests (" + requestedTests.size() + "): " + formatCurrency(labTotal)
                + "\nPrescription Items: " + rxItems.size()
                + "\nEstimated Visit Total: " + formatCurrency(estTotal)
                + "\n\nSave consultation and complete this appointment?";

        boolean confirmed = UiDialogs.confirm(
                getWindow(),
                "Complete & Save Visit",
                "Finalize Consultation for " + safeText(currentPatient.getFullName()) + "?",
                summary
        );
        if (!confirmed) {
            return;
        }

        // 5. Build Consultation via ConsultationBuilder & invoke facade
        try {
            ConsultationBuilder builder = new ConsultationBuilder(
                    currentAppointment.getId(),
                    currentPatient.getId(),
                    currentDoctor.getId()
            )
                    .withSymptoms(symptomsArea.getText())
                    .withVitalSigns(vitals)
                    .withDiagnosis(diagnosis)
                    .withNotes(clinicalNotesArea.getText())
                    .withRequestedTests(requestedTests);

            facade.completeConsultation(
                    currentAppointment.getId(),
                    builder,
                    new ArrayList<>(rxItems),
                    labPrices
            );

            mainLayout.openDoctorSchedule(
                    "Consultation saved and completed for " + safeText(currentPatient.getFullName())
                            + " (" + formatCurrency(estTotal) + " invoiced)."
            );
        } catch (RuntimeException e) {
            UiErrorHandler.showError(getWindow(), "Unable to Complete Visit", e);
        }
    }

    private VitalSigns parseVitalSigns() {
        String bp = textOrEmpty(bloodPressureField);
        String hrStr = textOrEmpty(heartRateField);
        String tempStr = textOrEmpty(temperatureField);
        String spo2Str = textOrEmpty(oxygenSaturationField);

        clearVitalFieldErrors();

        if (bp.isEmpty() && hrStr.isEmpty() && tempStr.isEmpty() && spo2Str.isEmpty()) {
            return null;
        }

        if (bp.isEmpty()) {
            UiDialogs.markFieldError(bloodPressureField, true);
            bloodPressureField.requestFocus();
            throw new IllegalArgumentException("Blood pressure is required when recording vital signs.");
        }

        int hr;
        try {
            hr = Integer.parseInt(hrStr);
            if (hr <= 0 || hr > 300) {
                throw new NumberFormatException("range");
            }
        } catch (NumberFormatException e) {
            UiDialogs.markFieldError(heartRateField, true);
            heartRateField.requestFocus();
            throw new IllegalArgumentException("Heart rate must be a whole number between 1 and 300 bpm.");
        }

        double temp;
        try {
            temp = Double.parseDouble(tempStr);
            if (Double.isNaN(temp) || temp < 30.0 || temp > 45.0) {
                throw new NumberFormatException("range");
            }
        } catch (NumberFormatException e) {
            UiDialogs.markFieldError(temperatureField, true);
            temperatureField.requestFocus();
            throw new IllegalArgumentException("Temperature must be a number between 30.0 and 45.0 °C.");
        }

        int spo2;
        try {
            spo2 = Integer.parseInt(spo2Str);
            if (spo2 < 0 || spo2 > 100) {
                throw new NumberFormatException("range");
            }
        } catch (NumberFormatException e) {
            UiDialogs.markFieldError(oxygenSaturationField, true);
            oxygenSaturationField.requestFocus();
            throw new IllegalArgumentException("Oxygen saturation must be a whole number between 0 and 100%.");
        }

        return new VitalSigns(bp, hr, temp, spo2);
    }

    private void clearVitalFieldErrors() {
        UiDialogs.markFieldError(bloodPressureField, false);
        UiDialogs.markFieldError(heartRateField, false);
        UiDialogs.markFieldError(temperatureField, false);
        UiDialogs.markFieldError(oxygenSaturationField, false);
    }

    private Map<String, Double> collectSelectedLabTests() {
        Map<String, Double> selected = new LinkedHashMap<>();
        for (Map.Entry<String, CheckBox> entry : catalogCheckboxes.entrySet()) {
            if (entry.getValue().isSelected()) {
                selected.put(entry.getKey(), LabTestCatalog.getDefaultPriceOrZero(entry.getKey()));
            }
        }
        selected.putAll(customLabTests);
        return selected;
    }

    private void updateTotalsPreview() {
        double fee = currentDoctor != null ? currentDoctor.getConsultationFee() : 0.0;
        Map<String, Double> selectedLabs = collectSelectedLabTests();
        double labTotal = selectedLabs.values().stream().mapToDouble(Double::doubleValue).sum();
        int rxCount = rxItems.size();
        String rxLabel = rxCount + (rxCount == 1 ? " item" : " items");

        labSubtotalLabel.setText(formatCurrency(labTotal));
        rxCountBadge.setText(rxLabel);
        footerFeeLabel.setText(formatCurrency(fee));
        footerLabLabel.setText(formatCurrency(labTotal));
        footerRxLabel.setText(rxLabel);
        footerTotalLabel.setText(formatCurrency(fee + labTotal));
    }

    private void refreshRxTable() {
        rxTable.setItems(FXCollections.observableArrayList(rxItems));
        rxTable.refresh();
    }

    private void configureMedicationCombo() {
        medicationCombo.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(Medication med, boolean empty) {
                super.updateItem(med, empty);
                if (empty || med == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                HBox row = new HBox(8);
                row.setAlignment(Pos.CENTER_LEFT);
                Label nameLbl = new Label(safeText(med.getName()));
                nameLbl.setStyle("-fx-text-fill: #0F172A;");
                Region spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);
                Label stockBadge = UiDialogs.createBadge(stockLabel(med), stockBadgeClass(med));
                row.getChildren().addAll(nameLbl, spacer, stockBadge);
                setGraphic(row);
                setText(null);
            }
        });
        medicationCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Medication med, boolean empty) {
                super.updateItem(med, empty);
                if (empty || med == null) {
                    setText(null);
                } else {
                    setText(safeText(med.getName()) + " (" + med.getStockQuantity() + " in stock)");
                }
            }
        });
        medicationCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null) {
                selectedMedStockBadge.setVisible(false);
                selectedMedStockBadge.setManaged(false);
            } else {
                selectedMedStockBadge.setText(stockLabel(newVal));
                selectedMedStockBadge.getStyleClass().setAll("badge", stockBadgeClass(newVal));
                selectedMedStockBadge.setVisible(true);
                selectedMedStockBadge.setManaged(true);
            }
        });
    }

    private void configureRxTable() {
        rxTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        rxTable.setPlaceholder(new Label("No medications added yet."));

        rxMedCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(safeText(c.getValue().getMedicationName())));
        rxDosageCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(safeText(c.getValue().getDosage())));
        rxFreqCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(safeText(c.getValue().getFrequency())));
        rxDaysCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(String.valueOf(c.getValue().getDurationDays())));
        rxQtyCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(String.valueOf(c.getValue().getQuantityRequested())));
        rxInstructionsCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(safeText(c.getValue().getInstructions())));

        rxActionCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        rxActionCol.setSortable(false);
        rxActionCol.setCellFactory(col -> new TableCell<>() {
            private final Button removeBtn = new Button("Remove");

            {
                removeBtn.getStyleClass().setAll("button", "btn-danger-outline", "btn-sm");
                removeBtn.setOnAction(e -> {
                    PrescriptionItem item = getItem();
                    if (item != null) {
                        rxItems.remove(item);
                        refreshRxTable();
                        updateTotalsPreview();
                    }
                });
            }

            @Override
            protected void updateItem(PrescriptionItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    setGraphic(removeBtn);
                    setText(null);
                }
            }
        });
    }

    private void configureActiveAppointmentCombo() {
        activeAppointmentCombo.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Appointment apt, boolean empty) {
                super.updateItem(apt, empty);
                setText(empty || apt == null ? null : formatAppointmentOption(apt));
            }
        });
        activeAppointmentCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Appointment apt, boolean empty) {
                super.updateItem(apt, empty);
                setText(empty || apt == null ? null : formatAppointmentOption(apt));
            }
        });
    }

    private String formatAppointmentOption(Appointment apt) {
        String patient = displayLookup != null ? displayLookup.patientName(apt.getPatientId()) : apt.getPatientId();
        String time = apt.getTimeSlot() != null ? apt.getTimeSlot().format(TIME_FORMAT) : "—";
        String date = apt.getDate() != null ? apt.getDate().toString() : "—";
        return date + " " + time + " — " + patient;
    }

    @FXML
    private void handleOpenSelectedActive() {
        Appointment selected = activeAppointmentCombo.getValue();
        if (selected != null) {
            loadWorkspace(selected.getId());
        }
    }

    @FXML
    private void handleBackToSchedule() {
        if (mainLayout != null) {
            mainLayout.navigateTo("doctor-schedule");
        }
    }

    private String stockLabel(Medication med) {
        if (med.isOutOfStock()) {
            return "Out of Stock (0)";
        }
        if (med.isLowStock()) {
            return "Low Stock (" + med.getStockQuantity() + ")";
        }
        return "In Stock (" + med.getStockQuantity() + ")";
    }

    private String stockBadgeClass(Medication med) {
        if (med.isOutOfStock()) {
            return "stock-out-of-stock";
        }
        if (med.isLowStock()) {
            return "stock-low-stock";
        }
        return "stock-in-stock";
    }

    private boolean hasMeaningfulAllergies(String allergies) {
        if (allergies == null || allergies.isBlank()) {
            return false;
        }
        String normalized = allergies.trim().toLowerCase(Locale.ROOT);
        return !normalized.equals("none")
                && !normalized.equals("n/a")
                && !normalized.equals("nil")
                && !normalized.equals("-");
    }

    private String textOrEmpty(TextField field) {
        return field != null && field.getText() != null ? field.getText().trim() : "";
    }

    private String formatCurrency(double amount) {
        return String.format("$%.2f", amount);
    }

    private String safeText(String value) {
        return (value == null || value.isBlank()) ? "—" : value.trim();
    }

    private Window getWindow() {
        Node node = workspacePane != null ? workspacePane : emptyStatePane;
        return (node != null && node.getScene() != null) ? node.getScene().getWindow() : null;
    }
}
