# CareFlow — Smart Hospital Management System

JavaFX 21 desktop application for hospital administration, reception, live queuing, clinical consultations, pharmacy inventory, and billing.

## Requirements
- **JDK 25** (`maven-compiler-plugin` source/target `25`)
- **Apache Maven 3.9+** (downloads JavaFX `21.0.6` and Gson `2.15.0` automatically)

## How to Run

### Via Maven (from project root)
```bash
mvn clean javafx:run
```

### Via IntelliJ IDEA
1. Open the project root (`pom.xml`) and set the Project SDK to **JDK 25**.
2. Run `org.careflow.hospital.Launcher` (or `org.careflow.hospital.HelloApplication`) with the **Working Directory** set to the project root.

## Data Storage
- Pre-seeded JSON files live in `data/*.json` and are loaded relative to the project root working directory.
- To reset and regenerate a fresh verified dataset at any time, run `org.careflow.hospital.DevDataSeeder`.

## Demo Accounts (`data/users.json`)

| Role | Username | Password |
| :--- | :--- | :--- |
| `ADMIN` | `admin` | `admin123` |
| `RECEPTIONIST` | `reception` | `pass123` |
| `DOCTOR` | `dr.karim` | `pass123` |
| `PHARMACIST` | `pharmacist` | `pass123` |
| `ACCOUNTANT` | `accountant` | `pass123` |

## Documentation
- **Final Report:** `docs/report/CareFlow_Hospital_Report.html` (PDF export script: `docs/report/export_pdf.ps1`)
- **UML Diagrams:** `docs/uml/` (editable SVG sources in `docs/uml/source/`)
