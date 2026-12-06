package app.kolay.fit.data

import app.kolay.fit.model.BiText
import app.kolay.fit.model.Equipment
import app.kolay.fit.model.Exercise
import app.kolay.fit.model.FocusArea
import app.kolay.fit.model.MuscleGroup

object ExerciseCatalog {

    val allExercises: List<Exercise> = listOf(
        // ==================== UPPER BODY - PUSH (14) ====================
        Exercise(
            id = "wall_pushup",
            name = BiText("Duvar Şınavı", "Wall Push-up"),
            muscleGroup = MuscleGroup.CHEST,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 1,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 12,
            baseRestSec = 45,
            metValue = 3.2f,
            cues = BiText(
                "Eller omuz hizasında duvarda, gövde düz çizgi halinde. Göğsü duvara yaklaştırıp nefes vererek it.",
                "Hands shoulder-width on wall, body straight. Lower chest gently toward wall and press back."
            ),
            harderExerciseId = "incline_pushup",
            lowImpact = true
        ),
        Exercise(
            id = "incline_pushup",
            name = BiText("Eğimli Şınav (Masa/Koltuk)", "Incline Push-up"),
            muscleGroup = MuscleGroup.CHEST,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 2,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 60,
            metValue = 4.0f,
            cues = BiText(
                "Eller sağlam bir masa veya tezgah kenarında, karın sıkı. Dirsekleri 45° açıyla geriye bük.",
                "Hands on a sturdy bench or counter, brace core. Keep elbows tucked at 45 degrees."
            ),
            easierExerciseId = "wall_pushup",
            harderExerciseId = "pushup",
            lowImpact = true
        ),
        Exercise(
            id = "knee_pushup",
            name = BiText("Diz Üstü Şınav", "Knee Push-up"),
            muscleGroup = MuscleGroup.CHEST,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 2,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 60,
            metValue = 4.2f,
            cues = BiText(
                "Dizlerden omuzlara düz bir hat koru, belin çukurlaşmasın. Kontrollü in, güçlü it.",
                "Keep a straight line from knees to shoulders. Lower under control, press powerfully."
            ),
            easierExerciseId = "incline_pushup",
            harderExerciseId = "pushup",
            lowImpact = true
        ),
        Exercise(
            id = "pushup",
            name = BiText("Klasik Şınav", "Standard Push-up"),
            muscleGroup = MuscleGroup.CHEST,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 60,
            metValue = 5.5f,
            cues = BiText(
                "Karın ve kalça sıkı, omuzlar kulaklardan uzak. Göğüs yere yaklaşırken nefes al, iterken ver.",
                "Brace core and glutes, keep shoulders packed. Inhale down, exhale as you press up."
            ),
            easierExerciseId = "knee_pushup",
            harderExerciseId = "diamond_pushup",
            lowImpact = true
        ),
        Exercise(
            id = "diamond_pushup",
            name = BiText("Elmas Şınav", "Diamond Push-up"),
            muscleGroup = MuscleGroup.ARMS,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 4,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 8,
            baseRestSec = 75,
            metValue = 6.2f,
            cues = BiText(
                "Başparmak ve işaret parmakları göğüs altında üçgen oluşturur. Arka kol ve iç göğsü hissederek in.",
                "Form a triangle with thumbs and index fingers below chest. Keep elbows close to ribs."
            ),
            easierExerciseId = "pushup",
            harderExerciseId = "decline_pushup",
            lowImpact = true
        ),
        Exercise(
            id = "decline_pushup",
            name = BiText("Ayaklar Yüksekte Şınav", "Decline Push-up"),
            muscleGroup = MuscleGroup.CHEST,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 5,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 8,
            baseRestSec = 75,
            metValue = 6.5f,
            cues = BiText(
                "Ayak parmakları basamak veya koltukta, üst göğüs odaklı. Bel çukurluğunu önlemek için karnı sık.",
                "Feet elevated on a bench or step to target upper chest. Brace core throughout."
            ),
            easierExerciseId = "diamond_pushup",
            lowImpact = true
        ),
        Exercise(
            id = "pike_pushup",
            name = BiText("Pike Şınav (Omuz)", "Pike Push-up"),
            muscleGroup = MuscleGroup.SHOULDERS,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 4,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 8,
            baseRestSec = 75,
            metValue = 5.8f,
            cues = BiText(
                "Kalçayı yukarı kaldırıp ters V şekli al, başın tepe noktasını ellerin biraz önüne indir.",
                "Pike hips high into an inverted V. Lower crown of head ahead of hands, press overhead."
            ),
            easierExerciseId = "pushup",
            lowImpact = true
        ),
        Exercise(
            id = "db_floor_press",
            name = BiText("Dambıl Yer Presi", "Dumbbell Floor Press"),
            muscleGroup = MuscleGroup.CHEST,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.DUMBBELLS,
            difficultyTier = 2,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 60,
            metValue = 4.5f,
            cues = BiText(
                "Sırt üstü yat, dizler bükülü. Dirsekler yere hafifçe dokunduğunda duraksayıp yukarı it.",
                "Lie back with knees bent. Pause lightly when triceps touch floor, then press cleanly."
            ),
            harderExerciseId = "db_bench_press",
            bodyweightFallbackId = "incline_pushup",
            lowImpact = true
        ),
        Exercise(
            id = "db_bench_press",
            name = BiText("Dambıl Göğüs Presi", "Dumbbell Chest Press"),
            muscleGroup = MuscleGroup.CHEST,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.DUMBBELLS,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 75,
            metValue = 5.0f,
            cues = BiText(
                "Kürek kemiklerini birbirine yaklaştır, dambılları kontrollü indirip göğüs hizasında buluştur.",
                "Pinch shoulder blades back. Lower dumbbells with control and press above chest."
            ),
            easierExerciseId = "db_floor_press",
            harderExerciseId = "bb_bench_press",
            bodyweightFallbackId = "pushup",
            lowImpact = true
        ),
        Exercise(
            id = "db_shoulder_press",
            name = BiText("Dambıl Omuz Presi", "Dumbbell Shoulder Press"),
            muscleGroup = MuscleGroup.SHOULDERS,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.DUMBBELLS,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 75,
            metValue = 5.0f,
            cues = BiText(
                "Ayakta veya otururken belini bükmeden karnı sık, dambılları baş üzerine kontrollü it.",
                "Stand or sit tall, brace ribs down, press dumbbells smoothly overhead without arching."
            ),
            harderExerciseId = "bb_ohp",
            bodyweightFallbackId = "pike_pushup",
            lowImpact = true
        ),
        Exercise(
            id = "db_lateral_raise",
            name = BiText("Dambıl Yan Açış", "Dumbbell Lateral Raise"),
            muscleGroup = MuscleGroup.SHOULDERS,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.DUMBBELLS,
            difficultyTier = 2,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 12,
            baseRestSec = 45,
            metValue = 4.0f,
            cues = BiText(
                "Dirsekler hafif bükülü, omuzları yukarı çekmeden kolları omuz hizasına yanlara aç.",
                "Soft bend in elbows. Raise arms to shoulder height without shrugging traps."
            ),
            bodyweightFallbackId = "prone_ytw",
            lowImpact = true
        ),
        Exercise(
            id = "db_tricep_ext",
            name = BiText("Dambıl Baş Üstü Arka Kol", "Overhead Tricep Extension"),
            muscleGroup = MuscleGroup.ARMS,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.DUMBBELLS,
            difficultyTier = 2,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 12,
            baseRestSec = 45,
            metValue = 4.0f,
            cues = BiText(
                "Üst kolları kulak yanında sabit tut, sadece dirsekten bükerek ağırlığı ensene indir ve aç.",
                "Keep upper arms locked beside ears, hinge only at elbows and extend fully."
            ),
            bodyweightFallbackId = "diamond_pushup",
            lowImpact = true
        ),
        Exercise(
            id = "band_chest_press",
            name = BiText("Direnç Bandı Göğüs Presi", "Resistance Band Chest Press"),
            muscleGroup = MuscleGroup.CHEST,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.RESISTANCE_BANDS,
            difficultyTier = 2,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 12,
            baseRestSec = 45,
            metValue = 4.2f,
            cues = BiText(
                "Bandı sırtının arkasından geçir, göğüs hizasında öne doğru itip göğsü sık.",
                "Loop band behind upper back, press forward at chest height and squeeze."
            ),
            bodyweightFallbackId = "pushup",
            lowImpact = true
        ),
        Exercise(
            id = "bb_bench_press",
            name = BiText("Halter Bench Press", "Barbell Bench Press"),
            muscleGroup = MuscleGroup.CHEST,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.BARBELL_BENCH,
            difficultyTier = 4,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 8,
            baseRestSec = 90,
            metValue = 6.0f,
            cues = BiText(
                "Ayaklar yere sağlam basar, barı alt göğse kontrollü indir ve düz yukarı it.",
                "Plant feet firmly, lower bar smoothly to mid-chest, drive vertically."
            ),
            easierExerciseId = "db_bench_press",
            bodyweightFallbackId = "pushup",
            lowImpact = true
        ),
        Exercise(
            id = "bb_ohp",
            name = BiText("Halter Omuz Presi", "Barbell Overhead Press"),
            muscleGroup = MuscleGroup.SHOULDERS,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.BARBELL_BENCH,
            difficultyTier = 4,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 8,
            baseRestSec = 90,
            metValue = 5.8f,
            cues = BiText(
                "Kalça ve karın sıkı, barı çene hizasından düz yukarı itip başı hafifçe öne al.",
                "Squeeze glutes and abs, press bar straight up past chin and lock out overhead."
            ),
            easierExerciseId = "db_shoulder_press",
            bodyweightFallbackId = "pike_pushup",
            lowImpact = true
        ),

        // ==================== UPPER BODY - PULL (14) ====================
        Exercise(
            id = "prone_ytw",
            name = BiText("Yüzüstü Y-T-W Sırt Aktivasyonu", "Prone Y-T-W Raises"),
            muscleGroup = MuscleGroup.BACK,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 1,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 45,
            metValue = 3.2f,
            cues = BiText(
                "Yüzüstü yat, alnı yere hafifçe yaklaştır, kolları sırayla Y, T ve W harflerine kaldırıp kürekleri sık.",
                "Lie face down, lift arms cleanly into Y, T, and W shapes while squeezing shoulder blades."
            ),
            harderExerciseId = "towel_row",
            lowImpact = true
        ),
        Exercise(
            id = "towel_row",
            name = BiText("Yüzüstü Çekiş (Sırt Sıkıştırma)", "Prone Floor Pull / Swimmers"),
            muscleGroup = MuscleGroup.BACK,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 2,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 12,
            baseRestSec = 45,
            metValue = 3.8f,
            cues = BiText(
                "Kolları öne uzatıp dirsekleri bel yanına güçlüce çek, her tekrarda 1 sn kürek kemiklerini sık.",
                "Extend arms overhead then pull elbows tightly toward ribs, pausing 1s at peak squeeze."
            ),
            easierExerciseId = "prone_ytw",
            lowImpact = true
        ),
        Exercise(
            id = "band_pull_apart",
            name = BiText("Direnç Bandı Arka Omuz Açış", "Band Pull-Apart"),
            muscleGroup = MuscleGroup.BACK,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.RESISTANCE_BANDS,
            difficultyTier = 1,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 15,
            baseRestSec = 45,
            metValue = 3.5f,
            cues = BiText(
                "Kollar omuz hizasında önde gergin, bandı göğsüne doğru yanlara aç ve yavaşça kapat.",
                "Hold band at shoulder height, pull horizontally until it touches chest, control return."
            ),
            harderExerciseId = "band_row",
            bodyweightFallbackId = "prone_ytw",
            lowImpact = true
        ),
        Exercise(
            id = "band_row",
            name = BiText("Oturarak Bant Çekiş", "Seated Resistance Band Row"),
            muscleGroup = MuscleGroup.BACK,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.RESISTANCE_BANDS,
            difficultyTier = 2,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 12,
            baseRestSec = 60,
            metValue = 4.2f,
            cues = BiText(
                "Bandı ayak tabanlarına geçir, sırt dik. Dirsekleri kalçaya doğru çekip kürekleri birleştir.",
                "Loop band around feet, sit tall. Pull elbows to ribs and squeeze upper back."
            ),
            easierExerciseId = "band_pull_apart",
            harderExerciseId = "band_lat_pulldown",
            bodyweightFallbackId = "towel_row",
            lowImpact = true
        ),
        Exercise(
            id = "band_lat_pulldown",
            name = BiText("Bant Lat Pulldown", "Resistance Band Lat Pulldown"),
            muscleGroup = MuscleGroup.BACK,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.RESISTANCE_BANDS,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 12,
            baseRestSec = 60,
            metValue = 4.5f,
            cues = BiText(
                "Kolları yukarı kaldırıp bandı göğüs üstüne doğru çek, omuzları kulaklardan uzak tut.",
                "Start with arms overhead, pull band wide toward upper chest while keeping shoulders down."
            ),
            easierExerciseId = "band_row",
            bodyweightFallbackId = "towel_row",
            lowImpact = true
        ),
        Exercise(
            id = "db_row",
            name = BiText("Tek Kol Dambıl Row", "One-Arm Dumbbell Row"),
            muscleGroup = MuscleGroup.BACK,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.DUMBBELLS,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 60,
            metValue = 5.0f,
            cues = BiText(
                "Sırt düz, bir el destek alırken diğer kolla dambılı kalça cebine doğru çek.",
                "Flat back with one hand supported. Drive elbow back toward hip pocket."
            ),
            harderExerciseId = "bb_bent_row",
            bodyweightFallbackId = "towel_row",
            lowImpact = true
        ),
        Exercise(
            id = "db_bicep_curl",
            name = BiText("Dambıl Biceps Curl", "Dumbbell Bicep Curl"),
            muscleGroup = MuscleGroup.ARMS,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.DUMBBELLS,
            difficultyTier = 2,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 12,
            baseRestSec = 45,
            metValue = 3.8f,
            cues = BiText(
                "Dirsekleri gövde yanında sabit tut, sallanmadan dambılları omuzuna kaldır ve yavaşça indir.",
                "Pin elbows by sides, curl smoothly without swinging torso, lower with control."
            ),
            harderExerciseId = "db_hammer_curl",
            bodyweightFallbackId = "towel_row",
            lowImpact = true
        ),
        Exercise(
            id = "db_hammer_curl",
            name = BiText("Dambıl Hammer Curl", "Dumbbell Hammer Curl"),
            muscleGroup = MuscleGroup.ARMS,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.DUMBBELLS,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 45,
            metValue = 4.0f,
            cues = BiText(
                "Avuç içleri birbirine bakar (nötr tutuş). Ön kol ve biceps'i birlikte çalıştırarak kaldır.",
                "Neutral palms facing each other. Lift smoothly keeping wrists straight."
            ),
            easierExerciseId = "db_bicep_curl",
            bodyweightFallbackId = "towel_row",
            lowImpact = true
        ),
        Exercise(
            id = "dead_hang",
            name = BiText("Barda Asılma (Kavrama & Sırt)", "Dead Hang"),
            muscleGroup = MuscleGroup.BACK,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.PULL_UP_BAR,
            difficultyTier = 2,
            isTimeBased = true,
            baseSets = 3,
            baseRepsOrSec = 25,
            baseRestSec = 60,
            metValue = 3.5f,
            cues = BiText(
                "Barı omuz genişliğinde kavra, omurgayı uzatırken omuzları kontrollü aktif tut.",
                "Grip bar shoulder-width, keep core lightly engaged and breathe steadily."
            ),
            harderExerciseId = "scap_pullup",
            bodyweightFallbackId = "prone_ytw",
            lowImpact = true
        ),
        Exercise(
            id = "scap_pullup",
            name = BiText("Skapular Barfiks (Omuz Çekiş)", "Scapular Pull-up"),
            muscleGroup = MuscleGroup.BACK,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.PULL_UP_BAR,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 60,
            metValue = 4.5f,
            cues = BiText(
                "Kollar düzken sadece kürek kemiklerini aşağı-arkaya çekerek göğsü hafifçe yükselt.",
                "With straight arms, depress shoulder blades to lift body slightly, pause 1s."
            ),
            easierExerciseId = "dead_hang",
            harderExerciseId = "negative_pullup",
            bodyweightFallbackId = "towel_row",
            lowImpact = true
        ),
        Exercise(
            id = "negative_pullup",
            name = BiText("Negatif Barfiks (Yavaş İniş)", "Negative Pull-up"),
            muscleGroup = MuscleGroup.BACK,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.PULL_UP_BAR,
            difficultyTier = 4,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 5,
            baseRestSec = 75,
            metValue = 5.5f,
            cues = BiText(
                "Bir basamakla bar üstüne çık, çene bar üstündeyken 4-5 saniyede kontrollü aşağı in.",
                "Step up so chin clears bar, then lower down slowly over 4-5 full seconds."
            ),
            easierExerciseId = "scap_pullup",
            harderExerciseId = "pullup",
            bodyweightFallbackId = "towel_row",
            lowImpact = true
        ),
        Exercise(
            id = "pullup",
            name = BiText("Klasik Barfiks", "Pull-up"),
            muscleGroup = MuscleGroup.BACK,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.PULL_UP_BAR,
            difficultyTier = 5,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 6,
            baseRestSec = 90,
            metValue = 7.0f,
            cues = BiText(
                "Göğsü bara doğru çek, dirsekleri yanlara ve aşağı yönlendir. Kontrollü in.",
                "Pull chest toward bar by driving elbows down. Lower under full control."
            ),
            easierExerciseId = "negative_pullup",
            bodyweightFallbackId = "towel_row",
            lowImpact = true
        ),
        Exercise(
            id = "kb_gorilla_row",
            name = BiText("Kettlebell Gorilla Row", "Kettlebell Gorilla Row"),
            muscleGroup = MuscleGroup.BACK,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.KETTLEBELL,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 60,
            metValue = 5.5f,
            cues = BiText(
                "Geniş duruş ve düz sırt ile kalçadan eğil, gövde dönmeden kettlebell'i beline çek.",
                "Wide hinge with flat back, row kettlebell to hip while keeping torso square."
            ),
            bodyweightFallbackId = "towel_row",
            lowImpact = true
        ),
        Exercise(
            id = "bb_bent_row",
            name = BiText("Halter Eğilerek Row", "Barbell Bent-Over Row"),
            muscleGroup = MuscleGroup.BACK,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.BARBELL_BENCH,
            difficultyTier = 4,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 8,
            baseRestSec = 90,
            metValue = 6.2f,
            cues = BiText(
                "Kalçadan 45° eğil, bel düz. Barı göbek deliğine doğru çekip kürek kemiklerini sık.",
                "Hinge 45 degrees with neutral spine. Pull barbell to lower ribcage."
            ),
            easierExerciseId = "db_row",
            bodyweightFallbackId = "towel_row",
            lowImpact = true
        ),

        // ==================== LOWER BODY (15) ====================
        Exercise(
            id = "chair_squat",
            name = BiText("Sandalyeye Squat", "Box / Chair Squat"),
            muscleGroup = MuscleGroup.LEGS,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 1,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 12,
            baseRestSec = 45,
            metValue = 3.8f,
            cues = BiText(
                "Kalçayı geriye göndererek sandalyeye hafifçe dokun ve topuklardan güç alıp kalk.",
                "Sit hips back to lightly tap a chair, drive through heels to stand tall."
            ),
            harderExerciseId = "bodyweight_squat",
            lowImpact = true
        ),
        Exercise(
            id = "bodyweight_squat",
            name = BiText("Vücut Ağırlığı Squat", "Bodyweight Squat"),
            muscleGroup = MuscleGroup.LEGS,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 2,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 15,
            baseRestSec = 60,
            metValue = 5.0f,
            cues = BiText(
                "Ayaklar omuz genişliğinde, dizler ayak parmağı yönünde. Göğüs dik in ve güçlü kalk.",
                "Feet shoulder-width, knees track over toes. Chest proud, drive up cleanly."
            ),
            easierExerciseId = "chair_squat",
            harderExerciseId = "split_squat",
            lowImpact = true
        ),
        Exercise(
            id = "split_squat",
            name = BiText("Split Squat (Adım Çömelme)", "Split Squat"),
            muscleGroup = MuscleGroup.LEGS,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 60,
            metValue = 5.4f,
            cues = BiText(
                "Bir adım önde, arka topuk havada. Arka dizi yere yaklaştırıp ön topukla yukarı it.",
                "Staggered stance, back heel lifted. Lower straight down and push through front heel."
            ),
            easierExerciseId = "bodyweight_squat",
            harderExerciseId = "bulgarian_split_squat",
            lowImpact = true
        ),
        Exercise(
            id = "bulgarian_split_squat",
            name = BiText("Bulgar Split Squat", "Bulgarian Split Squat"),
            muscleGroup = MuscleGroup.LEGS,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 5,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 8,
            baseRestSec = 75,
            metValue = 6.2f,
            cues = BiText(
                "Arka ayağın üstünü koltuk/sehpaya yerleştir, ön bacak yere paralel olana kadar in.",
                "Rear foot elevated behind you, drop hips vertically until front thigh is parallel."
            ),
            easierExerciseId = "split_squat",
            lowImpact = true
        ),
        Exercise(
            id = "reverse_lunge",
            name = BiText("Geriye Lunge", "Reverse Lunge"),
            muscleGroup = MuscleGroup.LEGS,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 60,
            metValue = 5.2f,
            cues = BiText(
                "Diz dostu varyasyon: bir ayağı geriye atıp alçal, ön bacaktan güç alarak başlangıca dön.",
                "Knee-friendly variation: step smoothly backward, lower hips, drive up via front leg."
            ),
            easierExerciseId = "chair_squat",
            harderExerciseId = "bulgarian_split_squat",
            lowImpact = true
        ),
        Exercise(
            id = "glute_bridge",
            name = BiText("Kalça Köprüsü (Glute Bridge)", "Glute Bridge"),
            muscleGroup = MuscleGroup.GLUTES,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 1,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 15,
            baseRestSec = 45,
            metValue = 3.8f,
            cues = BiText(
                "Sırt üstü yat, dizler bükülü. Topuklara basıp kalçayı yukarı kaldır ve tepede 1 sn sık.",
                "Lie back with knees bent, drive through heels, squeeze glutes for 1 second at top."
            ),
            harderExerciseId = "single_leg_bridge",
            lowImpact = true
        ),
        Exercise(
            id = "single_leg_bridge",
            name = BiText("Tek Bacak Kalça Köprüsü", "Single-Leg Glute Bridge"),
            muscleGroup = MuscleGroup.GLUTES,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 60,
            metValue = 4.6f,
            cues = BiText(
                "Bir dizini göğsüne yaklaştır veya düz uzat, yerdeki topukla kalçayı düz hizaya kaldır.",
                "Lift one leg off floor, drive through grounded heel without letting hips tilt."
            ),
            easierExerciseId = "glute_bridge",
            lowImpact = true
        ),
        Exercise(
            id = "calf_raise",
            name = BiText("Parmak Ucu Yükselme (Baldır)", "Standing Calf Raise"),
            muscleGroup = MuscleGroup.LEGS,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 1,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 18,
            baseRestSec = 30,
            metValue = 3.0f,
            cues = BiText(
                "Parmak uçlarında olabildiğince yukarı yüksel, tepede 1 sn bekle, yavaşça in.",
                "Rise high onto balls of feet, hold 1s at peak, lower slowly without bouncing."
            ),
            lowImpact = true
        ),
        Exercise(
            id = "wall_sit",
            name = BiText("Duvar Oturuşu (Wall Sit)", "Wall Sit Hold"),
            muscleGroup = MuscleGroup.LEGS,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 2,
            isTimeBased = true,
            baseSets = 3,
            baseRepsOrSec = 35,
            baseRestSec = 60,
            metValue = 4.0f,
            cues = BiText(
                "Sırt duvara tam yaslı, dizler 90° açıda. Elleri dizine dayamadan sabit nefesle bekle.",
                "Back flat against wall, thighs parallel to floor. Breathe steadily without hands on thighs."
            ),
            lowImpact = true
        ),
        Exercise(
            id = "db_goblet_squat",
            name = BiText("Dambıl Goblet Squat", "Dumbbell Goblet Squat"),
            muscleGroup = MuscleGroup.LEGS,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.DUMBBELLS,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 75,
            metValue = 5.8f,
            cues = BiText(
                "Tek dambılı göğüs önünde dikey tut, dirsekleri dizlerin içine doğru indirip kalk.",
                "Hold one dumbbell upright against chest, squat deep with proud posture."
            ),
            harderExerciseId = "bb_back_squat",
            bodyweightFallbackId = "bodyweight_squat",
            lowImpact = true
        ),
        Exercise(
            id = "db_rdl",
            name = BiText("Dambıl Romanian Deadlift", "Dumbbell Romanian Deadlift"),
            muscleGroup = MuscleGroup.GLUTES,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.DUMBBELLS,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 75,
            metValue = 5.5f,
            cues = BiText(
                "Dizler hafif kırık, sırt düz. Dambılları bacaklara yakın tutarak kalçayı geriye it, arka bacağı hissedince kalk.",
                "Soft knees, flat spine. Hinge hips straight back until hamstrings stretch, then drive hips forward."
            ),
            harderExerciseId = "bb_rdl",
            bodyweightFallbackId = "single_leg_bridge",
            lowImpact = true
        ),
        Exercise(
            id = "kb_goblet_squat",
            name = BiText("Kettlebell Goblet Squat", "Kettlebell Goblet Squat"),
            muscleGroup = MuscleGroup.LEGS,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.KETTLEBELL,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 75,
            metValue = 5.8f,
            cues = BiText(
                "Kettlebell'i kulplarından göğüs önünde tut, ağırlığı topuk ve orta ayağa vererek çök.",
                "Cradle kettlebell horns at chest, squat deep keeping torso tall."
            ),
            bodyweightFallbackId = "bodyweight_squat",
            lowImpact = true
        ),
        Exercise(
            id = "kb_swing",
            name = BiText("Kettlebell Swing", "Kettlebell Swing"),
            muscleGroup = MuscleGroup.GLUTES,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.KETTLEBELL,
            difficultyTier = 4,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 15,
            baseRestSec = 60,
            metValue = 7.5f,
            cues = BiText(
                "Kollarla kaldırma; kalçayı geriye kırıp patlayıcı şekilde ileri iterek kettlebell'i göğüs hizasına savur.",
                "Power comes from crisp hip snap, not arms. Brace abs at the top plank position."
            ),
            bodyweightFallbackId = "glute_bridge",
            lowImpact = true
        ),
        Exercise(
            id = "bb_back_squat",
            name = BiText("Halter Back Squat", "Barbell Back Squat"),
            muscleGroup = MuscleGroup.LEGS,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.BARBELL_BENCH,
            difficultyTier = 4,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 8,
            baseRestSec = 90,
            metValue = 6.5f,
            cues = BiText(
                "Barı üst sırta yerleştir, karına derin nefes alıp sabitle, kontrollü çök ve yüksel.",
                "Rest bar across upper traps, brace core tightly, squat smoothly to depth."
            ),
            easierExerciseId = "db_goblet_squat",
            bodyweightFallbackId = "split_squat",
            lowImpact = true
        ),
        Exercise(
            id = "bb_rdl",
            name = BiText("Halter Romanian Deadlift", "Barbell Romanian Deadlift"),
            muscleGroup = MuscleGroup.GLUTES,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.BARBELL_BENCH,
            difficultyTier = 4,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 8,
            baseRestSec = 90,
            metValue = 6.2f,
            cues = BiText(
                "Barı kaval kemiğine yakın tut, sırtı bozmadan kalçayı geriye gönder ve kalçadan kilitle.",
                "Keep bar close to thighs and shins, hinge back with flat spine, lock out with glutes."
            ),
            easierExerciseId = "db_rdl",
            bodyweightFallbackId = "single_leg_bridge",
            lowImpact = true
        ),

        // ==================== CORE (10) ====================
        Exercise(
            id = "dead_bug",
            name = BiText("Dead Bug (Bel Dostu Karın)", "Dead Bug"),
            muscleGroup = MuscleGroup.CORE,
            focusArea = FocusArea.CORE,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 1,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 45,
            metValue = 3.5f,
            cues = BiText(
                "Beli yere tam yapıştır. Ters kol ve bacağı yere yaklaştırırken bel boşluğu oluşmasın.",
                "Press lower back into floor. Extend opposite arm and leg slowly without arching."
            ),
            harderExerciseId = "hollow_hold",
            lowImpact = true
        ),
        Exercise(
            id = "bird_dog",
            name = BiText("Bird Dog (Denge & Merkez)", "Bird Dog"),
            muscleGroup = MuscleGroup.CORE,
            focusArea = FocusArea.CORE,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 1,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 45,
            metValue = 3.2f,
            cues = BiText(
                "Dört ayak pozisyonunda ters kol ve bacağı düz uzat, kalçayı döndürmeden 1 sn dur.",
                "On all fours, reach opposite arm and leg long while keeping hips level."
            ),
            harderExerciseId = "plank",
            lowImpact = true
        ),
        Exercise(
            id = "plank",
            name = BiText("Ön Kol Plank", "Forearm Plank"),
            muscleGroup = MuscleGroup.CORE,
            focusArea = FocusArea.CORE,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 2,
            isTimeBased = true,
            baseSets = 3,
            baseRepsOrSec = 30,
            baseRestSec = 45,
            metValue = 4.0f,
            cues = BiText(
                "Dirsekler omuz altında, kulaktan topuğa düz hat. Kalçayı ne sarkıt ne yukarı dik.",
                "Elbows under shoulders, straight line from head to heels. Squeeze glutes and abs."
            ),
            easierExerciseId = "bird_dog",
            harderExerciseId = "hollow_hold",
            lowImpact = true
        ),
        Exercise(
            id = "side_plank",
            name = BiText("Yan Plank", "Side Plank"),
            muscleGroup = MuscleGroup.CORE,
            focusArea = FocusArea.CORE,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 3,
            isTimeBased = true,
            baseSets = 3,
            baseRepsOrSec = 25,
            baseRestSec = 45,
            metValue = 4.2f,
            cues = BiText(
                "Ön kol üzerinde yan dur, kalçayı yukarı kaldır ve yan karın kaslarını sabit tut.",
                "Stack feet or stagger them, lift hips high into a straight side line."
            ),
            easierExerciseId = "plank",
            lowImpact = true
        ),
        Exercise(
            id = "hollow_hold",
            name = BiText("Hollow Body Tutuş", "Hollow Body Hold"),
            muscleGroup = MuscleGroup.CORE,
            focusArea = FocusArea.CORE,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 4,
            isTimeBased = true,
            baseSets = 3,
            baseRepsOrSec = 25,
            baseRestSec = 60,
            metValue = 4.8f,
            cues = BiText(
                "Bel yere yapışık, omuzlar ve bacaklar yerden birkaç cm yukarıda muz şekli koru.",
                "Glue lower back to floor, lift shoulders and straight legs to hold a tight hollow arc."
            ),
            easierExerciseId = "dead_bug",
            lowImpact = true
        ),
        Exercise(
            id = "bicycle_crunch",
            name = BiText("Bisiklet Mekik", "Bicycle Crunch"),
            muscleGroup = MuscleGroup.CORE,
            focusArea = FocusArea.CORE,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 16,
            baseRestSec = 45,
            metValue = 4.5f,
            cues = BiText(
                "Boynu çekmeden omuzu karşı dize çevir, diğer bacağı kontrollü tam uzat.",
                "Rotate shoulder toward opposite knee without pulling your neck."
            ),
            easierExerciseId = "dead_bug",
            lowImpact = true
        ),
        Exercise(
            id = "russian_twist",
            name = BiText("Russian Twist", "Russian Twist"),
            muscleGroup = MuscleGroup.CORE,
            focusArea = FocusArea.CORE,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 16,
            baseRestSec = 45,
            metValue = 4.2f,
            cues = BiText(
                "Göğüs dik, gövde hafif geride. Sadece elleri değil tüm üst gövdeyi yanlara çevir.",
                "Chest proud, lean back slightly, rotate ribcage cleanly side to side."
            ),
            lowImpact = true
        ),
        Exercise(
            id = "leg_raise",
            name = BiText("Yatarak Bacak Kaldırma", "Lying Leg Raise"),
            muscleGroup = MuscleGroup.CORE,
            focusArea = FocusArea.CORE,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 4,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 60,
            metValue = 4.6f,
            cues = BiText(
                "Eller kalça yanında, bel yerden kalkmadan düz bacakları kaldır ve yavaşça yere yaklaştır.",
                "Keep lower back pressed down; raise straight legs and lower slowly without touching floor."
            ),
            easierExerciseId = "dead_bug",
            harderExerciseId = "hanging_knee_raise",
            lowImpact = true
        ),
        Exercise(
            id = "mountain_climber",
            name = BiText("Dağ Tırmanışı (Mountain Climber)", "Mountain Climbers"),
            muscleGroup = MuscleGroup.CORE,
            focusArea = FocusArea.CORE,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 3,
            isTimeBased = true,
            baseSets = 3,
            baseRepsOrSec = 30,
            baseRestSec = 45,
            metValue = 7.2f,
            cues = BiText(
                "Yüksek plank pozisyonunda kalçayı sallamadan dizleri sırayla göğüse seri şekilde çek.",
                "From high plank, drive knees smoothly toward chest without bouncing hips."
            ),
            easierExerciseId = "plank",
            lowImpact = false
        ),
        Exercise(
            id = "hanging_knee_raise",
            name = BiText("Barda Diz Çekiş", "Hanging Knee Raise"),
            muscleGroup = MuscleGroup.CORE,
            focusArea = FocusArea.CORE,
            requiredEquipment = Equipment.PULL_UP_BAR,
            difficultyTier = 4,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 60,
            metValue = 5.0f,
            cues = BiText(
                "Sallanmayı durdur, karın gücüyle dizleri göğüs hizasına kaldırıp yavaşça indir.",
                "Stop swing, curl pelvis and knees up using abs, lower under control."
            ),
            easierExerciseId = "leg_raise",
            bodyweightFallbackId = "leg_raise",
            lowImpact = true
        ),

        // ==================== CARDIO & CONDITIONING (10) ====================
        Exercise(
            id = "marching_in_place",
            name = BiText("Tempolu Yerinde Yürüyüş", "Brisk Marching in Place"),
            muscleGroup = MuscleGroup.CARDIO,
            focusArea = FocusArea.CARDIO,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 1,
            isTimeBased = true,
            baseSets = 3,
            baseRepsOrSec = 45,
            baseRestSec = 30,
            metValue = 4.5f,
            cues = BiText(
                "Dizleri kalça hizasına doğru canlı kaldır, kolları aktif sallayarak nabzı yükselt.",
                "Pump arms briskly and lift knees comfortably to elevate heart rate without joint impact."
            ),
            harderExerciseId = "step_jacks",
            lowImpact = true
        ),
        Exercise(
            id = "step_jacks",
            name = BiText("Zıplamasız Step Jack", "Low-Impact Step Jacks"),
            muscleGroup = MuscleGroup.CARDIO,
            focusArea = FocusArea.CARDIO,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 1,
            isTimeBased = true,
            baseSets = 3,
            baseRepsOrSec = 40,
            baseRestSec = 30,
            metValue = 5.0f,
            cues = BiText(
                "Bir ayağı yana açarken kolları baş üstünde birleştir, sonra diğer tarafa akıcı geç.",
                "Step one foot out while raising arms overhead; alternate rhythmically with zero jump impact."
            ),
            easierExerciseId = "marching_in_place",
            harderExerciseId = "jumping_jacks",
            lowImpact = true
        ),
        Exercise(
            id = "shadow_boxing",
            name = BiText("Gölge Boksu (Tempolu)", "Shadow Boxing"),
            muscleGroup = MuscleGroup.CARDIO,
            focusArea = FocusArea.CARDIO,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 2,
            isTimeBased = true,
            baseSets = 3,
            baseRepsOrSec = 45,
            baseRestSec = 30,
            metValue = 6.2f,
            cues = BiText(
                "Hafif diz kırık, seri yumruk kombinasyonları ve ayak adımlamalarıyla temponu koru.",
                "Stay light on your feet, throw crisp jab-cross combos with active core rotation."
            ),
            harderExerciseId = "skaters",
            lowImpact = true
        ),
        Exercise(
            id = "jumping_jacks",
            name = BiText("Jumping Jacks", "Jumping Jacks"),
            muscleGroup = MuscleGroup.CARDIO,
            focusArea = FocusArea.CARDIO,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 2,
            isTimeBased = true,
            baseSets = 3,
            baseRepsOrSec = 40,
            baseRestSec = 30,
            metValue = 7.5f,
            cues = BiText(
                "Ayak parmak uçlarına yumuşak in, ritmik nefes alarak kolları ve bacakları eşzamanlı aç.",
                "Land softly on balls of feet, keep a steady breathing rhythm throughout."
            ),
            easierExerciseId = "step_jacks",
            harderExerciseId = "high_knees",
            lowImpact = false
        ),
        Exercise(
            id = "high_knees",
            name = BiText("Yüksek Diz Koşusu", "High Knees"),
            muscleGroup = MuscleGroup.CARDIO,
            focusArea = FocusArea.CARDIO,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 3,
            isTimeBased = true,
            baseSets = 3,
            baseRepsOrSec = 30,
            baseRestSec = 45,
            metValue = 8.5f,
            cues = BiText(
                "Gövde dik, dizleri hızlıca bel hizasına çek. Ayak uçlarında seri temas et.",
                "Drive knees briskly toward waist height with quick, light foot contacts."
            ),
            easierExerciseId = "marching_in_place",
            harderExerciseId = "burpees",
            lowImpact = false
        ),
        Exercise(
            id = "skaters",
            name = BiText("Buz Patencisi Sıçrayışı (Skaters)", "Lateral Skaters"),
            muscleGroup = MuscleGroup.CARDIO,
            focusArea = FocusArea.CARDIO,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 3,
            isTimeBased = true,
            baseSets = 3,
            baseRepsOrSec = 35,
            baseRestSec = 45,
            metValue = 7.5f,
            cues = BiText(
                "Yanlara doğru yumuşak sıçra, tek ayakta kısa denge kurup diğer yöne it.",
                "Bound smoothly side to side, stick each landing briefly before pushing back."
            ),
            easierExerciseId = "step_jacks",
            lowImpact = false
        ),
        Exercise(
            id = "burpees_no_jump",
            name = BiText("Zıplamasız Burpee (Walkout)", "No-Jump Walkout Burpee"),
            muscleGroup = MuscleGroup.CARDIO,
            focusArea = FocusArea.CARDIO,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 60,
            metValue = 6.8f,
            cues = BiText(
                "Eller yere, adımlayarak plank'a geç, tekrar adımla kalk ve kolları yukarı uzat.",
                "Hands down, step back to plank, step feet back in and stand tall — zero jumping."
            ),
            easierExerciseId = "step_jacks",
            harderExerciseId = "burpees",
            lowImpact = true
        ),
        Exercise(
            id = "burpees",
            name = BiText("Tam Burpee", "Full Burpee"),
            muscleGroup = MuscleGroup.CARDIO,
            focusArea = FocusArea.CARDIO,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 5,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 60,
            metValue = 9.5f,
            cues = BiText(
                "Plank'a atla, gövdeyi kontrol et, sıçrayarak toparlan ve yukarı zıpla.",
                "Hop back to strong plank, spring feet to hands, finish with a crisp vertical jump."
            ),
            easierExerciseId = "burpees_no_jump",
            lowImpact = false
        ),
        Exercise(
            id = "squat_jumps",
            name = BiText("Sıçramalı Squat (Jump Squat)", "Jump Squats"),
            muscleGroup = MuscleGroup.CARDIO,
            focusArea = FocusArea.CARDIO,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 4,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 12,
            baseRestSec = 60,
            metValue = 8.5f,
            cues = BiText(
                "Yarım squat'tan patlayıcı yüksel, parmak ucundan topuğa sessiz ve yumuşak in.",
                "Explode upward from quarter squat and absorb landing softly into the next rep."
            ),
            easierExerciseId = "bodyweight_squat",
            lowImpact = false
        ),
        Exercise(
            id = "full_gym_rowing",
            name = BiText("Kürek Ergometresi / Hızlı Kondisyon", "Gym Conditioning / Rowing"),
            muscleGroup = MuscleGroup.CARDIO,
            focusArea = FocusArea.CARDIO,
            requiredEquipment = Equipment.FULL_GYM,
            difficultyTier = 3,
            isTimeBased = true,
            baseSets = 3,
            baseRepsOrSec = 60,
            baseRestSec = 45,
            metValue = 8.0f,
            cues = BiText(
                "Bacaklardan iterek başla, ardından sırtı geriye yasla ve kolu göğüse çek.",
                "Drive hard with legs first, hinge torso slightly, then finish pull with arms."
            ),
            bodyweightFallbackId = "shadow_boxing",
            lowImpact = true
        ),

        // ==================== MOBILITY & RECOVERY (6) ====================
        Exercise(
            id = "cat_cow",
            name = BiText("Kedi-İnek Omurga Akışı", "Cat-Cow Spine Flow"),
            muscleGroup = MuscleGroup.MOBILITY,
            focusArea = FocusArea.MOBILITY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 1,
            isTimeBased = true,
            baseSets = 2,
            baseRepsOrSec = 40,
            baseRestSec = 20,
            metValue = 2.5f,
            cues = BiText(
                "Nefes alırken göğsü aç, nefes verirken sırtı kubbe yap. Yavaş ve akıcı ol.",
                "Inhale to open chest, exhale to round upper back gently in sync with breath."
            ),
            lowImpact = true
        ),
        Exercise(
            id = "worlds_greatest_stretch",
            name = BiText("Dünyanın En İyi Esnemesi", "World's Greatest Stretch"),
            muscleGroup = MuscleGroup.MOBILITY,
            focusArea = FocusArea.MOBILITY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 2,
            isTimeBased = false,
            baseSets = 2,
            baseRepsOrSec = 8,
            baseRestSec = 30,
            metValue = 3.0f,
            cues = BiText(
                "Derin lunge pozisyonunda iç kolu tavana doğru döndür; kalça ve sırt aynı anda açılsın.",
                "From a deep lunge, reach inside arm toward the ceiling to open hips and thoracic spine."
            ),
            lowImpact = true
        ),
        Exercise(
            id = "hip_flexor_stretch",
            name = BiText("Kalça Fleksörü Açma", "Kneeling Hip Flexor Stretch"),
            muscleGroup = MuscleGroup.MOBILITY,
            focusArea = FocusArea.MOBILITY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 1,
            isTimeBased = true,
            baseSets = 2,
            baseRepsOrSec = 30,
            baseRestSec = 20,
            metValue = 2.3f,
            cues = BiText(
                "Tek diz yerde, kalçayı hafifçe öne it ve aynı taraf kolu yukarı uzatarak esnet.",
                "Half-kneeling stance, squeeze rear glute gently and feel front hip lengthen."
            ),
            lowImpact = true
        ),
        Exercise(
            id = "thoracic_rotation",
            name = BiText("Açık Kitap Sırt Rotasyonu", "Open Book Thoracic Rotation"),
            muscleGroup = MuscleGroup.MOBILITY,
            focusArea = FocusArea.MOBILITY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 1,
            isTimeBased = false,
            baseSets = 2,
            baseRepsOrSec = 8,
            baseRestSec = 20,
            metValue = 2.3f,
            cues = BiText(
                "Yan yat, dizler 90° bükülü. Üst kolu kitap gibi diğer yana aç ve gözle takip et.",
                "Lie on side with knees bent; sweep top arm across to open chest while knees stay down."
            ),
            lowImpact = true
        ),
        Exercise(
            id = "childs_pose",
            name = BiText("Çocuk Pozu & Derin Nefes", "Child's Pose Recovery"),
            muscleGroup = MuscleGroup.MOBILITY,
            focusArea = FocusArea.MOBILITY,
            requiredEquipment = Equipment.BODYWEIGHT,
            difficultyTier = 1,
            isTimeBased = true,
            baseSets = 2,
            baseRepsOrSec = 40,
            baseRestSec = 15,
            metValue = 2.0f,
            cues = BiText(
                "Kalçayı topuklara yasla, kolları ileri uzat ve 4 sn al / 6 sn ver nefesiyle gevşe.",
                "Sink hips toward heels, walk fingertips forward, breathe deeply into upper back."
            ),
            lowImpact = true
        ),
        Exercise(
            id = "machine_chest_press",
            name = BiText("Makine Göğüs / Kablo Presi", "Machine / Cable Chest Press"),
            muscleGroup = MuscleGroup.CHEST,
            focusArea = FocusArea.UPPER_BODY,
            requiredEquipment = Equipment.FULL_GYM,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 75,
            metValue = 4.8f,
            cues = BiText(
                "Koltuk yüksekliğini tutamaklar orta göğüs hizasında olacak şekilde ayarla, kontrollü it.",
                "Adjust seat so handles align with mid-chest; press smoothly without locking elbows harshly."
            ),
            bodyweightFallbackId = "pushup",
            lowImpact = true
        ),
        Exercise(
            id = "leg_press",
            name = BiText("Leg Press Makinesi", "Leg Press"),
            muscleGroup = MuscleGroup.LEGS,
            focusArea = FocusArea.LOWER_BODY,
            requiredEquipment = Equipment.FULL_GYM,
            difficultyTier = 3,
            isTimeBased = false,
            baseSets = 3,
            baseRepsOrSec = 10,
            baseRestSec = 75,
            metValue = 5.5f,
            cues = BiText(
                "Ayaklar platformda omuz genişliğinde, alt sırt koltuğa tam temas halinde it.",
                "Feet shoulder-width on sled, keep lower back glued to pad and never hyperextend knees."
            ),
            bodyweightFallbackId = "bodyweight_squat",
            lowImpact = true
        )
    )

    private val byIdMap: Map<String, Exercise> = allExercises.associateBy { it.id }

    fun findById(id: String): Exercise? = byIdMap[id]

    fun effectiveEquipment(owned: Set<Equipment>): Set<Equipment> {
        val result = owned.toMutableSet()
        result.add(Equipment.BODYWEIGHT)
        if (Equipment.FULL_GYM in result) {
            result.addAll(Equipment.entries)
        }
        return result
    }

    fun availableFor(owned: Set<Equipment>): List<Exercise> {
        val allowed = effectiveEquipment(owned)
        return allExercises.filter { it.requiredEquipment in allowed }
    }

    fun bodyweightAlternative(id: String): Exercise? {
        val ex = byIdMap[id] ?: return null
        if (ex.requiredEquipment == Equipment.BODYWEIGHT) return null
        return ex.bodyweightFallbackId?.let { byIdMap[it] }
    }
}
