package org.careflow.hospital.service.finance.decorator;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Doctor;
import org.careflow.hospital.model.InvoiceItem;
import org.careflow.hospital.model.Medication;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BillDecoratorTest {

    @Test
    void baseConsultationBillCalculatesFeeAndReturnsItem() {
        Billable bill = new BaseConsultationBill(300.0);

        assertEquals(300.0, bill.calculateTotal(), 0.001);
        List<InvoiceItem> items = bill.getItems();
        assertEquals(1, items.size());
        assertEquals("Consultation Fee", items.get(0).getDescription());
        assertEquals(1, items.get(0).getQuantity());
        assertEquals(300.0, items.get(0).getUnitPrice(), 0.001);
    }

    @Test
    void baseConsultationBillFromDoctorUsesDoctorFeeAndName() {
        Doctor doctor = new Doctor(
                "D-1", "U-1", "Ahmed Ali", "01000000000", "DEP-1",
                "Cardiology", Set.of(DayOfWeek.MONDAY),
                LocalTime.of(9, 0), LocalTime.of(17, 0), 30, 450.0
        );

        Billable bill = new BaseConsultationBill(doctor);

        assertEquals(450.0, bill.calculateTotal(), 0.001);
        assertEquals("Consultation - Dr. Ahmed Ali", bill.getItems().get(0).getDescription());
    }

    @Test
    void fullDecoratorChainCalculatesTotalAndItemsCorrectly() {
        Medication med = new Medication("M-1", "Panadol", "Analgesic", 50, 10, 25.0);

        Billable bill = new BaseConsultationBill(300.0);
        bill = new MedicationBillDecorator(bill, med, 2);             // +50.0 -> 350.0
        bill = new LabTestBillDecorator(bill, "CBC", 150.0);          // +150.0 -> 500.0
        bill = new DiscountDecorator(bill, 50.0);                     // -50.0 -> 450.0

        assertEquals(450.0, bill.calculateTotal(), 0.001);
        List<InvoiceItem> items = bill.getItems();
        assertEquals(3, items.size());
        assertEquals("Consultation Fee", items.get(0).getDescription());
        assertEquals("Medication: Panadol", items.get(1).getDescription());
        assertEquals(50.0, items.get(1).getAmount(), 0.001);
        assertEquals("Lab Test: CBC", items.get(2).getDescription());
        assertEquals(150.0, items.get(2).getAmount(), 0.001);
    }

    @Test
    void percentageDiscountAndFloorAtZeroWorkProperly() {
        Billable base = new BaseConsultationBill(200.0);
        DiscountDecorator percentDiscount = DiscountDecorator.percentage(base, 15.0);
        assertEquals(170.0, percentDiscount.calculateTotal(), 0.001);
        assertEquals(30.0, percentDiscount.getDiscountAmount(), 0.001);

        DiscountDecorator hugeDiscount = new DiscountDecorator(base, 500.0);
        assertEquals(0.0, hugeDiscount.calculateTotal(), 0.001);
        assertEquals(200.0, hugeDiscount.getDiscountAmount(), 0.001);
    }

    @Test
    void invalidInputsThrowInvalidOperationException() {
        assertThrows(InvalidOperationException.class, () -> new BaseConsultationBill(-10.0));
        assertThrows(InvalidOperationException.class, () -> new BaseConsultationBill((Doctor) null));

        Billable base = new BaseConsultationBill(100.0);
        assertThrows(InvalidOperationException.class, () -> new MedicationBillDecorator(null, "Aspirin", 1, 10.0));
        assertThrows(InvalidOperationException.class, () -> new MedicationBillDecorator(base, "Aspirin", 0, 10.0));
        assertThrows(InvalidOperationException.class, () -> new MedicationBillDecorator(base, "Aspirin", 1, -5.0));
        assertThrows(InvalidOperationException.class, () -> new LabTestBillDecorator(base, "", 50.0));
        assertThrows(InvalidOperationException.class, () -> new LabTestBillDecorator(base, "X-Ray", -1.0));
        assertThrows(InvalidOperationException.class, () -> new DiscountDecorator(base, -10.0));
        assertThrows(InvalidOperationException.class, () -> DiscountDecorator.percentage(base, 120.0));
    }
}
