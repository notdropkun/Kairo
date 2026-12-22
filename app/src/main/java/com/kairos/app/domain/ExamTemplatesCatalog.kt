package com.kairos.app.domain

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class ExamTemplateId {
    NEET_UG,
    JEE_MAIN,
    CBSE_CLASS_10,
    CBSE_CLASS_12
}

enum class Cbse12Stream(val label: String) {
    SCIENCE("Science"),
    PCM("Science (PCM)"),
    PCB("Science (PCB)"),
    PCMB("Science (PCMB)"),
    COMMERCE("Commerce"),
    HUMANITIES("Humanities")
}

data class ExamColorOption(
    val label: String,
    val hex: Long
)

val EXAM_COLOR_PALETTE = listOf(
    ExamColorOption("Sapphire", 0xFF5D8BF4),
    ExamColorOption("Emerald", 0xFF39C695),
    ExamColorOption("Amethyst", 0xFF9E7BFF),
    ExamColorOption("Orchid", 0xFFD972B2),
    ExamColorOption("Rose", 0xFFE56B84),
    ExamColorOption("Cyan Mist", 0xFF3CBFD4)
)

data class TemplateSubjectSpec(
    val name: String,
    val targetHours: Float,
    val chapters: List<String>,
    val subjectCode: String? = null,
    val isCoreDefault: Boolean = true,
    val isOptional: Boolean = false,
    val streams: Set<Cbse12Stream> = emptySet(),
    val isMathOnly: Boolean = false,
    val isBioOnly: Boolean = false
)

data class RoutineMilestoneSpec(
    val dayOffset: Long,
    val topicTitle: String,
    val subjectIndex: Int
)

data class OfficialExamTemplate(
    val id: ExamTemplateId,
    val badge: String,
    val examName: String,
    val subtitle: String,
    val scheduleStatusBadge: String,
    val isOfficialDateConfirmed: Boolean,
    val primaryExamDate: LocalDate,
    val secondaryExamDate: LocalDate? = null,
    val secondaryDateLabel: String? = null,
    val defaultColorHex: Long,
    val datasetVersion: String,
    val sourceUrl: String,
    val updatedRoutine: String,
    val dailyRoutineBlocks: List<String>,
    val subjects: List<TemplateSubjectSpec>,
    val starterMilestones: List<RoutineMilestoneSpec>
) {
    val defaultDaysOut: Long
        get() = ChronoUnit.DAYS.between(LocalDate.now(), primaryExamDate).coerceAtLeast(1L)

    fun defaultExamEpochMs(useSecondaryDate: Boolean = false): Long {
        val date = if (useSecondaryDate && secondaryExamDate != null) secondaryExamDate else primaryExamDate
        return date.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    fun subjectsFor(cbse12Stream: Cbse12Stream): List<TemplateSubjectSpec> {
        if (id != ExamTemplateId.CBSE_CLASS_12) return subjects
        return subjects.filter { spec ->
            if (spec.streams.isNotEmpty()) {
                cbse12Stream in spec.streams
            } else {
                when (cbse12Stream) {
                    Cbse12Stream.PCM -> !spec.isBioOnly
                    Cbse12Stream.PCB -> !spec.isMathOnly
                    Cbse12Stream.PCMB, Cbse12Stream.SCIENCE -> true
                    Cbse12Stream.COMMERCE, Cbse12Stream.HUMANITIES -> false
                }
            }
        }
    }

    /**
     * Stream is a sorting preference, not an enrollment restriction. Every scheduled
     * subject is selectable. Leave missing chapter lists empty rather than inventing them.
     * Existing curated chapters are preserved by stable subject code.
     */
    fun selectableSubjects(stream: Cbse12Stream): List<TemplateSubjectSpec> {
        val grade = Cbse2027Schedule.classNumber(id) ?: return subjectsFor(stream)
        val existing = subjects.associateBy { it.subjectCode }
        val recommended = if (grade == 12) {
            subjectsFor(if (stream == Cbse12Stream.SCIENCE) Cbse12Stream.PCMB else stream)
                .mapNotNull { it.subjectCode }.toSet()
        } else subjects.mapNotNull { it.subjectCode }.toSet()
        val dated = Cbse2027Schedule.papers.filter { it.classNumber == grade }
        return dated.sortedWith(compareBy<Cbse2027Schedule.Paper> { it.code !in recommended }
            .thenBy { it.subject }).map { paper ->
            existing[paper.code] ?: TemplateSubjectSpec(
                name = paper.subject.lowercase(java.util.Locale.ROOT)
                    .replaceFirstChar { it.titlecase(java.util.Locale.ROOT) },
                subjectCode = paper.code,
                targetHours = 20f,
                chapters = emptyList(),
                isCoreDefault = false,
                isOptional = true
            )
        }
    }

    fun totalChapters(cbse12Stream: Cbse12Stream = Cbse12Stream.PCM): Int {
        return subjectsFor(cbse12Stream).sumOf { it.chapters.size }
    }
}

object ExamTemplatesCatalog {

    val all: List<OfficialExamTemplate> = listOf(
        OfficialExamTemplate(
            id = ExamTemplateId.NEET_UG,
            badge = "NEET UG (2026 Baseline)",
            examName = "NEET UG (2026 NMC Baseline • 2027 Notice Pending)",
            subtitle = "NMC 2026 baseline syllabus (2027 notice pending on nmc.org.in / neet.nta.nic.in)",
            scheduleStatusBadge = "2026 Baseline • 2027 Notice Pending",
            isOfficialDateConfirmed = false,
            primaryExamDate = LocalDate.of(2027, 5, 2),
            defaultColorHex = 0xFF2EC98E,
            datasetVersion = "nmc-neet-2026-baseline-v1",
            sourceUrl = "https://cdnbbsr.s3waas.gov.in/s37bc1ec1d9c3426357e69acd5bf320061/uploads/2026/01/20260102588210790.pdf",
            updatedRoutine = "Daily Block: NCERT Biology active recall • Physics numericals • Chemistry mechanisms & practicals",
            dailyRoutineBlocks = listOf(
                "NCERT Biology unit review & active recall",
                "Physics timed MCQs & Experimental Skills",
                "Chemistry Physical, Inorganic & Organic drills"
            ),
            subjects = listOf(
                TemplateSubjectSpec(
                    name = "Biology (Botany & Zoology)",
                    targetHours = 180f,
                    chapters = listOf(
                        "Unit 1: Diversity in Living World",
                        "Unit 2: Structural Organisation in Animals and Plants",
                        "Unit 3: Cell Structure and Function",
                        "Unit 4: Plant Physiology",
                        "Unit 5: Human Physiology",
                        "Unit 6: Reproduction",
                        "Unit 7: Genetics and Evolution",
                        "Unit 8: Biology and Human Welfare",
                        "Unit 9: Biotechnology and Its Applications",
                        "Unit 10: Ecology and Environment"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Physics (NMC Baseline)",
                    targetHours = 135f,
                    chapters = listOf(
                        "Unit 1: Physics and Measurement",
                        "Unit 2: Kinematics",
                        "Unit 3: Laws of Motion",
                        "Unit 4: Work, Energy, and Power",
                        "Unit 5: Rotational Motion",
                        "Unit 6: Gravitation",
                        "Unit 7: Properties of Solids and Liquids",
                        "Unit 8: Thermodynamics",
                        "Unit 9: Kinetic Theory of Gases",
                        "Unit 10: Oscillations and Waves",
                        "Unit 11: Electrostatics",
                        "Unit 12: Current Electricity",
                        "Unit 13: Magnetic Effects of Current and Magnetism",
                        "Unit 14: Electromagnetic Induction and Alternating Currents",
                        "Unit 15: Electromagnetic Waves",
                        "Unit 16: Optics",
                        "Unit 17: Dual Nature of Matter and Radiation",
                        "Unit 18: Atoms and Nuclei",
                        "Unit 19: Electronic Devices",
                        "Unit 20: Experimental Skills"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Chemistry (NMC Baseline)",
                    targetHours = 135f,
                    chapters = listOf(
                        "Unit 1: Some Basic Concepts in Chemistry",
                        "Unit 2: Atomic Structure",
                        "Unit 3: Chemical Bonding and Molecular Structure",
                        "Unit 4: Chemical Thermodynamics",
                        "Unit 5: Solutions",
                        "Unit 6: Equilibrium",
                        "Unit 7: Redox Reactions and Electrochemistry",
                        "Unit 8: Chemical Kinetics",
                        "Unit 9: Classification of Elements and Periodicity in Properties",
                        "Unit 10: p-Block Elements",
                        "Unit 11: d- and f-Block Elements",
                        "Unit 12: Co-ordination Compounds",
                        "Unit 13: Purification and Characterisation of Organic Compounds",
                        "Unit 14: Some Basic Principles of Organic Chemistry",
                        "Unit 15: Hydrocarbons",
                        "Unit 16: Organic Compounds Containing Halogens",
                        "Unit 17: Organic Compounds Containing Oxygen",
                        "Unit 18: Organic Compounds Containing Nitrogen",
                        "Unit 19: Biomolecules",
                        "Unit 20: Principles Related to Practical Chemistry"
                    )
                )
            ),
            starterMilestones = listOf(
                RoutineMilestoneSpec(3L, "Biology Diversity & Cell Structure Review", 0),
                RoutineMilestoneSpec(7L, "Physics Mechanics & Kinematics Drill", 1),
                RoutineMilestoneSpec(14L, "Chemistry Bonding & Thermodynamics Review", 2)
            )
        ),
        OfficialExamTemplate(
            id = ExamTemplateId.JEE_MAIN,
            badge = "JEE Main 2027",
            examName = "JEE Main 2027 (NTA Official Syllabus)",
            subtitle = "Verified NTA 2027 Paper 1 PCM syllabus (14 Maths, 20 Physics, 20 Chemistry units)",
            scheduleStatusBadge = "Official 2027 Syllabus • jeemain.nta.nic.in",
            isOfficialDateConfirmed = true,
            primaryExamDate = LocalDate.of(2027, 1, 20),
            secondaryExamDate = LocalDate.of(2027, 4, 2),
            secondaryDateLabel = "Session 2 • Apr 2027",
            defaultColorHex = 0xFF4F8CFF,
            datasetVersion = "nta-jee-main-2027-s1-v1",
            sourceUrl = "https://cdnbbsr.s3waas.gov.in/s3f8e59f4b2fe7c5705bf878bbd494ccdf/uploads/2026/10/20261024683680768.pdf",
            updatedRoutine = "Daily Block: Mathematics problem drills • Physics derivations & PYQs • Chemistry mechanisms & numericals",
            dailyRoutineBlocks = listOf(
                "Mathematics timed JEE Main unit drills",
                "Physics concept derivations & Experimental Skills",
                "Chemistry Physical, Inorganic & Organic practice"
            ),
            subjects = listOf(
                TemplateSubjectSpec(
                    name = "Mathematics (JEE Main 2027)",
                    targetHours = 160f,
                    chapters = listOf(
                        "Unit 1: Sets, Relations and Functions",
                        "Unit 2: Complex Numbers and Quadratic Equations",
                        "Unit 3: Matrices and Determinants",
                        "Unit 4: Permutations and Combinations",
                        "Unit 5: Binomial Theorem and Its Simple Applications",
                        "Unit 6: Sequence and Series",
                        "Unit 7: Limit, Continuity and Differentiability",
                        "Unit 8: Integral Calculus",
                        "Unit 9: Differential Equations",
                        "Unit 10: Co-ordinate Geometry",
                        "Unit 11: Three Dimensional Geometry",
                        "Unit 12: Vector Algebra",
                        "Unit 13: Statistics and Probability",
                        "Unit 14: Trigonometry"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Physics (JEE Main 2027)",
                    targetHours = 150f,
                    chapters = listOf(
                        "Unit 1: Units and Measurements",
                        "Unit 2: Kinematics",
                        "Unit 3: Laws of Motion",
                        "Unit 4: Work, Energy and Power",
                        "Unit 5: Rotational Motion",
                        "Unit 6: Gravitation",
                        "Unit 7: Properties of Solids and Liquids",
                        "Unit 8: Thermodynamics",
                        "Unit 9: Kinetic Theory of Gases",
                        "Unit 10: Oscillations and Waves",
                        "Unit 11: Electrostatics",
                        "Unit 12: Current Electricity",
                        "Unit 13: Magnetic Effects of Current and Magnetism",
                        "Unit 14: Electromagnetic Induction and Alternating Currents",
                        "Unit 15: Electromagnetic Waves",
                        "Unit 16: Optics",
                        "Unit 17: Dual Nature of Matter and Radiation",
                        "Unit 18: Atoms and Nuclei",
                        "Unit 19: Electronic Devices",
                        "Unit 20: Experimental Skills"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Chemistry (JEE Main 2027)",
                    targetHours = 140f,
                    chapters = listOf(
                        "Unit 1: Some Basic Concepts in Chemistry",
                        "Unit 2: Atomic Structure",
                        "Unit 3: Chemical Bonding and Molecular Structure",
                        "Unit 4: Chemical Thermodynamics",
                        "Unit 5: Solutions",
                        "Unit 6: Equilibrium",
                        "Unit 7: Redox Reactions and Electrochemistry",
                        "Unit 8: Chemical Kinetics",
                        "Unit 9: Classification of Elements and Periodicity in Properties",
                        "Unit 10: p-Block Elements",
                        "Unit 11: d- and f-Block Elements",
                        "Unit 12: Coordination Compounds",
                        "Unit 13: Purification and Characterisation of Organic Compounds",
                        "Unit 14: Some Basic Principles of Organic Chemistry",
                        "Unit 15: Hydrocarbons",
                        "Unit 16: Organic Compounds Containing Halogens",
                        "Unit 17: Organic Compounds Containing Oxygen",
                        "Unit 18: Organic Compounds Containing Nitrogen",
                        "Unit 19: Biomolecules",
                        "Unit 20: Principles Related to Practical Chemistry"
                    )
                )
            ),
            starterMilestones = listOf(
                RoutineMilestoneSpec(3L, "Calculus Limits & Continuity Practice", 0),
                RoutineMilestoneSpec(7L, "Rotational Motion & Electrostatics Drill", 1),
                RoutineMilestoneSpec(14L, "Coordination Compounds & GOC Review", 2)
            )
        ),
        OfficialExamTemplate(
            id = ExamTemplateId.CBSE_CLASS_10,
            badge = "CBSE Class X 2026–27",
            examName = "CBSE Class 10 Boards (2026–27 Curriculum)",
            subtitle = "2026–27 Secondary Curriculum • Main 2027 dates by subject",
            scheduleStatusBadge = "Official main dates • 6 Nov 2026",
            isOfficialDateConfirmed = true,
            primaryExamDate = LocalDate.of(2027, 2, 16),
            defaultColorHex = 0xFFD972B2,
            datasetVersion = "cbse-class10-2026-27-datesheet-20261106",
            sourceUrl = "https://cbseacademic.nic.in/curriculum_2027.html",
            updatedRoutine = "Board Strategy: NCERT Exercises & Exemplar • Science Concepts & Ray Diagrams • SST Competency Chapters",
            dailyRoutineBlocks = listOf(
                "Mathematics Standard/Basic NCERT exercises",
                "Science chemical equations, circuits & diagrams",
                "Social Science History/Geography/Civics/Eco recall"
            ),
            subjects = listOf(
                TemplateSubjectSpec(
                    name = "Mathematics Standard",
                    subjectCode = "041",
                    targetHours = 70f,
                    isCoreDefault = true,
                    chapters = listOf(
                        "Real Numbers",
                        "Polynomials",
                        "Pair of Linear Equations in Two Variables",
                        "Quadratic Equations",
                        "Arithmetic Progressions",
                        "Triangles",
                        "Coordinate Geometry",
                        "Introduction to Trigonometry",
                        "Some Applications of Trigonometry",
                        "Circles",
                        "Areas Related to Circles",
                        "Surface Areas and Volumes",
                        "Statistics",
                        "Probability"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Mathematics Basic",
                    subjectCode = "241",
                    targetHours = 60f,
                    isCoreDefault = false,
                    isOptional = true,
                    chapters = listOf(
                        "Real Numbers",
                        "Polynomials",
                        "Pair of Linear Equations in Two Variables",
                        "Quadratic Equations",
                        "Arithmetic Progressions",
                        "Triangles",
                        "Coordinate Geometry",
                        "Introduction to Trigonometry",
                        "Some Applications of Trigonometry",
                        "Circles",
                        "Areas Related to Circles",
                        "Surface Areas and Volumes",
                        "Statistics",
                        "Probability"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Science",
                    subjectCode = "086",
                    targetHours = 65f,
                    isCoreDefault = true,
                    chapters = listOf(
                        "Chemical Reactions and Equations",
                        "Acids, Bases and Salts",
                        "Metals and Non-metals",
                        "Carbon and its Compounds",
                        "Life Processes",
                        "Control and Coordination",
                        "How do Organisms Reproduce?",
                        "Heredity",
                        "Light – Reflection and Refraction",
                        "The Human Eye and the Colourful World",
                        "Electricity",
                        "Magnetic Effects of Electric Current",
                        "Our Environment"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Social Science",
                    subjectCode = "087",
                    targetHours = 55f,
                    isCoreDefault = true,
                    chapters = listOf(
                        "History: The Rise of Nationalism in Europe",
                        "History: Nationalism in India",
                        "History: The Making of a Global World",
                        "History: The Age of Industrialisation",
                        "History: Print Culture and the Modern World",
                        "Geography: Resources and Development",
                        "Geography: Forest and Wildlife Resources",
                        "Geography: Water Resources",
                        "Geography: Agriculture",
                        "Geography: Minerals and Energy Resources",
                        "Geography: Manufacturing Industries",
                        "Geography: Lifelines of National Economy",
                        "Pol Sci: Power-sharing",
                        "Pol Sci: Federalism",
                        "Pol Sci: Gender, Religion and Caste",
                        "Pol Sci: Political Parties",
                        "Pol Sci: Outcomes of Democracy",
                        "Economics: Development",
                        "Economics: Sectors of the Indian Economy",
                        "Economics: Money and Credit",
                        "Economics: Globalisation and the Indian Economy"
                    )
                ),
                TemplateSubjectSpec(
                    name = "English Language & Literature",
                    subjectCode = "184",
                    targetHours = 35f,
                    isCoreDefault = true,
                    chapters = listOf(
                        "Reading Comprehension (Discursive & Case-based)",
                        "Grammar & Formal Writing Skills",
                        "First Flight: Prose",
                        "First Flight: Poetry",
                        "Footprints Without Feet"
                    )
                ),
                TemplateSubjectSpec(
                    name = "English Communicative",
                    subjectCode = "101",
                    targetHours = 35f,
                    isCoreDefault = false,
                    isOptional = true,
                    chapters = listOf(
                        "Reading Skills",
                        "Writing Skills",
                        "Grammar",
                        "Literature Reader (Fiction, Poetry, Drama)"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Hindi Course A",
                    subjectCode = "002",
                    targetHours = 30f,
                    isCoreDefault = true,
                    chapters = listOf(
                        "Apthit Gadyansh & Kavyansh",
                        "Vyakaran (Vyavaharik)",
                        "Kshitij Part 2 (Gadya & Kavya)",
                        "Kritika Part 2",
                        "Rachnatmak Lekhan"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Hindi Course B",
                    subjectCode = "085",
                    targetHours = 30f,
                    isCoreDefault = false,
                    isOptional = true,
                    chapters = listOf(
                        "Apthit Bodh",
                        "Vyakaran",
                        "Sparsh Part 2 (Gadya & Padya)",
                        "Sanchayan Part 2",
                        "Lekhan Kaushal"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Computer Applications",
                    subjectCode = "165",
                    targetHours = 25f,
                    isCoreDefault = false,
                    isOptional = true,
                    chapters = listOf(
                        "Unit 1: Networking",
                        "Unit 2: HTML",
                        "Unit 3: Cyber Ethics"
                    )
                )
            ),
            starterMilestones = listOf(
                RoutineMilestoneSpec(3L, "Maths Trigonometry & Quadratics NCERT Revision", 0),
                RoutineMilestoneSpec(7L, "Science Electricity & Carbon Compounds Review", 2),
                RoutineMilestoneSpec(12L, "Social Science Map & Competency Practice", 3)
            )
        ),
        OfficialExamTemplate(
            id = ExamTemplateId.CBSE_CLASS_12,
            badge = "CBSE Class XII 2026–27",
            examName = "CBSE Class 12 Boards (2026–27 Curriculum)",
            subtitle = "Official cbseacademic.nic.in 2026–27 Senior Secondary Curriculum (Science / Commerce / Humanities)",
            scheduleStatusBadge = "Official main dates • 6 Nov 2026",
            isOfficialDateConfirmed = true,
            primaryExamDate = LocalDate.of(2027, 2, 16),
            defaultColorHex = 0xFFA26BFA,
            datasetVersion = "cbse-class12-2026-27-datesheet-20261106",
            sourceUrl = "https://cbseacademic.nic.in/curriculum_2027.html",
            updatedRoutine = "CBSE Competency Routine: NCERT Derivations & Exercises • Case-Based Questions • Marking-Scheme Practice",
            dailyRoutineBlocks = listOf(
                "Core stream derivations, numericals & NCERT examples",
                "Elective conceptual problems & case-based framing",
                "Language reading, writing & literature review"
            ),
            subjects = listOf(
                // Science Stream (PCM / PCB / PCMB)
                TemplateSubjectSpec(
                    name = "Physics",
                    subjectCode = "042",
                    targetHours = 95f,
                    streams = setOf(Cbse12Stream.PCM, Cbse12Stream.PCB, Cbse12Stream.PCMB),
                    chapters = listOf(
                        "Chapter 1: Electric Charges and Fields",
                        "Chapter 2: Electrostatic Potential and Capacitance",
                        "Chapter 3: Current Electricity",
                        "Chapter 4: Moving Charges and Magnetism",
                        "Chapter 5: Magnetism and Matter",
                        "Chapter 6: Electromagnetic Induction",
                        "Chapter 7: Alternating Current",
                        "Chapter 8: Electromagnetic Waves",
                        "Chapter 9: Ray Optics and Optical Instruments",
                        "Chapter 10: Wave Optics",
                        "Chapter 11: Dual Nature of Radiation and Matter",
                        "Chapter 12: Atoms",
                        "Chapter 13: Nuclei",
                        "Chapter 14: Semiconductor Electronics: Materials, Devices and Simple Circuits"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Chemistry",
                    subjectCode = "043",
                    targetHours = 90f,
                    streams = setOf(Cbse12Stream.PCM, Cbse12Stream.PCB, Cbse12Stream.PCMB),
                    chapters = listOf(
                        "Unit 1: Solutions",
                        "Unit 2: Electrochemistry",
                        "Unit 3: Chemical Kinetics",
                        "Unit 4: d- and f-Block Elements",
                        "Unit 5: Coordination Compounds",
                        "Unit 6: Haloalkanes and Haloarenes",
                        "Unit 7: Alcohols, Phenols and Ethers",
                        "Unit 8: Aldehydes, Ketones and Carboxylic Acids",
                        "Unit 9: Amines",
                        "Unit 10: Biomolecules"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Mathematics",
                    subjectCode = "041",
                    targetHours = 100f,
                    streams = setOf(Cbse12Stream.PCM, Cbse12Stream.PCMB, Cbse12Stream.COMMERCE),
                    isMathOnly = true,
                    chapters = listOf(
                        "Relations and Functions",
                        "Inverse Trigonometric Functions",
                        "Matrices",
                        "Determinants",
                        "Continuity and Differentiability",
                        "Application of Derivatives",
                        "Integrals",
                        "Application of Integrals",
                        "Differential Equations",
                        "Vector Algebra",
                        "Three Dimensional Geometry",
                        "Linear Programming",
                        "Probability"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Biology",
                    subjectCode = "044",
                    targetHours = 85f,
                    streams = setOf(Cbse12Stream.PCB, Cbse12Stream.PCMB),
                    isBioOnly = true,
                    chapters = listOf(
                        "Chapter 1: Sexual Reproduction in Flowering Plants",
                        "Chapter 2: Human Reproduction",
                        "Chapter 3: Reproductive Health",
                        "Chapter 4: Principles of Inheritance and Variation",
                        "Chapter 5: Molecular Basis of Inheritance",
                        "Chapter 6: Evolution",
                        "Chapter 7: Human Health and Diseases",
                        "Chapter 8: Microbes in Human Welfare",
                        "Chapter 9: Biotechnology - Principles and Processes",
                        "Chapter 10: Biotechnology and its Applications",
                        "Chapter 11: Organisms and Populations",
                        "Chapter 12: Ecosystem",
                        "Chapter 13: Biodiversity and its Conservation"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Computer Science",
                    subjectCode = "083",
                    targetHours = 65f,
                    isCoreDefault = false,
                    isOptional = true,
                    streams = setOf(Cbse12Stream.PCM, Cbse12Stream.PCMB, Cbse12Stream.COMMERCE),
                    chapters = listOf(
                        "Unit 1: Computational Thinking and Programming – 2",
                        "Unit 2: Computer Networks",
                        "Unit 3: Database Management"
                    )
                ),
                // Commerce Stream
                TemplateSubjectSpec(
                    name = "Accountancy",
                    subjectCode = "055",
                    targetHours = 95f,
                    streams = setOf(Cbse12Stream.COMMERCE),
                    chapters = listOf(
                        "Unit 1: Accounting for Partnership Firms",
                        "Unit 2: Accounting for Companies",
                        "Unit 3: Analysis of Financial Statements",
                        "Unit 4: Cash Flow Statement",
                        "Unit 5: Computerised Accounting (Optional Alternative)"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Business Studies",
                    subjectCode = "054",
                    targetHours = 75f,
                    streams = setOf(Cbse12Stream.COMMERCE),
                    chapters = listOf(
                        "Unit 1: Nature and Significance of Management",
                        "Unit 2: Principles of Management",
                        "Unit 3: Business Environment",
                        "Unit 4: Planning",
                        "Unit 5: Organising",
                        "Unit 6: Staffing",
                        "Unit 7: Directing",
                        "Unit 8: Controlling",
                        "Unit 9: Financial Management",
                        "Unit 10: Financial Markets",
                        "Unit 11: Marketing",
                        "Unit 12: Consumer Protection"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Economics",
                    subjectCode = "030",
                    targetHours = 80f,
                    streams = setOf(Cbse12Stream.COMMERCE, Cbse12Stream.HUMANITIES),
                    chapters = listOf(
                        "Macro Unit 1: National Income and Related Aggregates",
                        "Macro Unit 2: Money and Banking",
                        "Macro Unit 3: Determination of Income and Employment",
                        "Macro Unit 4: Government Budget and the Economy",
                        "Macro Unit 5: Balance of Payments",
                        "IED Unit 6: Development Experience (1947–90) and Economic Reforms since 1991",
                        "IED Unit 7: Current Challenges Facing Indian Economy",
                        "IED Unit 8: Development Experience of India – A Comparison with Neighbours"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Applied Mathematics",
                    subjectCode = "241",
                    targetHours = 80f,
                    isCoreDefault = false,
                    isOptional = true,
                    streams = setOf(Cbse12Stream.COMMERCE, Cbse12Stream.HUMANITIES),
                    chapters = listOf(
                        "Unit 1: Numbers, Quantification and Numerical Applications",
                        "Unit 2: Algebra",
                        "Unit 3: Calculus",
                        "Unit 4: Probability Distributions",
                        "Unit 5: Inferential Statistics",
                        "Unit 6: Time-Based Data",
                        "Unit 7: Financial Mathematics",
                        "Unit 8: Linear Programming"
                    )
                ),
                // Humanities Stream
                TemplateSubjectSpec(
                    name = "History",
                    subjectCode = "027",
                    targetHours = 80f,
                    streams = setOf(Cbse12Stream.HUMANITIES),
                    chapters = listOf(
                        "Theme 1: Bricks, Beads and Bones (Harappan Civilisation)",
                        "Theme 2: Kings, Farmers and Towns",
                        "Theme 3: Kinship, Caste and Class",
                        "Theme 4: Thinkers, Beliefs and Buildings",
                        "Theme 5: Through the Eyes of Travellers",
                        "Theme 6: Bhakti-Sufi Traditions",
                        "Theme 7: An Imperial Capital: Vijayanagara",
                        "Theme 8: Peasants, Zamindars and the State",
                        "Theme 10: Colonialism and the Countryside",
                        "Theme 11: Rebels and the Raj",
                        "Theme 13: Mahatma Gandhi and the Nationalist Movement",
                        "Theme 15: Framing the Constitution"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Political Science",
                    subjectCode = "028",
                    targetHours = 75f,
                    streams = setOf(Cbse12Stream.HUMANITIES),
                    chapters = listOf(
                        "World: The End of Bipolarity",
                        "World: Contemporary Centres of Power",
                        "World: Contemporary South Asia",
                        "World: International Organisations",
                        "World: Security in the Contemporary World",
                        "World: Environment and Natural Resources",
                        "World: Globalisation",
                        "India: Challenges of Nation Building",
                        "India: Era of One-Party Dominance",
                        "India: Politics of Planned Development",
                        "India: India's External Relations",
                        "India: Challenges to and Restoration of the Congress System",
                        "India: The Crisis of Democratic Order",
                        "India: Regional Aspirations",
                        "India: Recent Developments in Indian Politics"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Geography",
                    subjectCode = "029",
                    targetHours = 75f,
                    streams = setOf(Cbse12Stream.HUMANITIES),
                    chapters = listOf(
                        "Human Geo: Nature and Scope",
                        "Human Geo: The World Population Distribution, Density and Growth",
                        "Human Geo: Human Development",
                        "Human Geo: Primary Activities",
                        "Human Geo: Secondary Activities",
                        "Human Geo: Tertiary and Quaternary Activities",
                        "Human Geo: Transport and Communication",
                        "Human Geo: International Trade",
                        "India: Population Distribution, Density, Growth and Composition",
                        "India: Human Settlements",
                        "India: Land Resources and Agriculture",
                        "India: Water Resources",
                        "India: Mineral and Energy Resources",
                        "India: Planning and Sustainable Development in Indian Context",
                        "India: Transport and Communication",
                        "India: International Trade",
                        "India: Geographical Perspective on Selected Issues and Problems"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Psychology",
                    subjectCode = "037",
                    targetHours = 65f,
                    isCoreDefault = false,
                    isOptional = true,
                    streams = setOf(Cbse12Stream.HUMANITIES, Cbse12Stream.PCB),
                    chapters = listOf(
                        "Unit 1: Variations in Psychological Attributes",
                        "Unit 2: Self and Personality",
                        "Unit 3: Meeting Life Challenges",
                        "Unit 4: Psychological Disorders",
                        "Unit 5: Therapeutic Approaches",
                        "Unit 6: Attitude and Social Cognition",
                        "Unit 7: Social Influence and Group Processes"
                    )
                ),
                // Shared Languages
                TemplateSubjectSpec(
                    name = "English Core",
                    subjectCode = "301",
                    targetHours = 35f,
                    streams = Cbse12Stream.entries.toSet(),
                    chapters = listOf(
                        "Section A: Reading Skills (Unseen Passages)",
                        "Section B: Creative Writing Skills",
                        "Flamingo: Prose",
                        "Flamingo: Poetry",
                        "Vistas: Supplementary Reader"
                    )
                ),
                TemplateSubjectSpec(
                    name = "Hindi Core",
                    subjectCode = "302",
                    targetHours = 35f,
                    isCoreDefault = false,
                    isOptional = true,
                    streams = Cbse12Stream.entries.toSet(),
                    chapters = listOf(
                        "Apthit Bodh",
                        "Abhivyakti aur Madhyam",
                        "Aroh Part 2 (Kavya & Gadya)",
                        "Vitan Part 2"
                    )
                )
            ),
            starterMilestones = listOf(
                RoutineMilestoneSpec(3L, "Core Subject Unit 1–2 NCERT Derivations & Review", 0),
                RoutineMilestoneSpec(7L, "Second Subject Problem Set & Case-Study Drill", 1),
                RoutineMilestoneSpec(12L, "Section-Wise CBSE Pattern Practice", 2)
            )
        )
    )
}
