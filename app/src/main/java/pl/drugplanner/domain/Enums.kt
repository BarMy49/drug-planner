package pl.drugplanner.domain

enum class MedicationForm { TABLET, CAPSULE, LIQUID, DROPS, SACHET, INJECTION, OTHER }

enum class MedicationKind { MEDICINE, SUPPLEMENT }

enum class TimingType { SLOT, EXACT }

enum class MealRelation { NONE, BEFORE, WITH, AFTER }

enum class RecurrenceType { DAILY, WEEKDAYS, INTERVAL, AS_NEEDED }

enum class IntakeStatus { TAKEN, SKIPPED }

enum class StockReason { INTAKE, UNDO, REFILL, CORRECTION }

enum class DoseStatus { UPCOMING, DUE, OVERDUE, TAKEN, SKIPPED, SNOOZED }
