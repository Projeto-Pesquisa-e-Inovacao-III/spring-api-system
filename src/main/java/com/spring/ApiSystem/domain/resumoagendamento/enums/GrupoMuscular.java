package com.spring.ApiSystem.domain.resumoagendamento.enums;

public enum GrupoMuscular {
    ABDOMINALS("Abdominais"),
    ABDUCTORS("Abdutores"),
    ADDUCTORS("Adutores"),
    ANKLE_STABILIZERS("Estabilizadores do tornozelo"),
    ANKLES("Tornozelos"),
    BACK("Costas"),
    BICEPS("Bíceps"),
    BRACHIALIS("Braquial"),
    CALVES("Panturrilhas"),
    CARDIOVASCULAR_SYSTEM("Sistema cardiovascular"),
    CHEST("Peito"),
    CORE("Core"),
    DELTOIDS("Deltoides"),
    FEET("Pés"),
    FOREARMS("Antebraços"),
    GLUTES("Glúteos"),
    GRIP_MUSCLES("Músculos da pegada"),
    GROIN("Virilha"),
    HAMSTRINGS("Posteriores de coxa"),
    HANDS("Mãos"),
    HIP_FLEXORS("Flexores do quadril"),
    INNER_THIGHS("Parte interna das coxas"),
    LATISSIMUS_DORSI("Latíssimo do dorso"),
    LEVATOR_SCAPULAE("Levantador da escápula"),
    LOWER_ABS("Abdômen inferior"),
    LOWER_BACK("Lombar"),
    OBLIQUES("Oblíquos"),
    PECTORALS("Peitorais"),
    QUADRICEPS("Quadríceps"),
    REAR_DELTOIDS("Deltoides posteriores"),
    RHOMBOIDS("Romboides"),
    ROTATOR_CUFF("Manguito rotador"),
    SERRATUS_ANTERIOR("Serrátil anterior"),
    SHINS("Canelas"),
    SHOULDERS("Ombros"),
    SOLEUS("Sóleo"),
    SPINE("Coluna vertebral"),
    STERNOCLEIDOMASTOID("Esternocleidomastoideo"),
    TRAPEZIUS("Trapézio"),
    TRICEPS("Tríceps"),
    UPPER_BACK("Parte superior das costas"),
    UPPER_CHEST("Peitoral superior"),
    WRIST_EXTENSORS("Extensores do punho"),
    WRIST_FLEXORS("Flexores do punho"),
    WRISTS("Punhos");

    private final String traducao;

    GrupoMuscular(String traducao) {
        this.traducao = traducao;
    }

    public String getTraducao() {
        return traducao;
    }
}