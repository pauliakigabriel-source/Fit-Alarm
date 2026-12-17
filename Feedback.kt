package com.fitalarm.app.pose

/** Mensagens de orientação em tempo real. [isCorrection] pinta a mensagem de âmbar na tela. */
enum class Feedback(val text: String, val isCorrection: Boolean = false, val holdMs: Long = 600L) {
    NONE("", false, 0L),
    NO_PERSON("Não encontrei você. Entre no enquadramento.", true),
    SHOW_FULL_BODY("Afaste o celular e mostre o corpo inteiro.", true),
    FACE_CAMERA("Fique de frente para a câmera.", true),
    GET_PUSHUP_POSITION("Fique na posição de flexão, de lado para a câmera.", true),
    GET_PLANK_POSITION("Fique na posição de prancha, de lado para a câmera.", true),
    GET_STANDING("Fique em pé, com o corpo inteiro visível.", true),
    GET_STANDING_JACK("Fique em pé, de frente, braços ao lado e pés juntos.", true),
    GET_LYING("Deite-se de lado para a câmera, joelhos dobrados.", true),
    READY("Posição reconhecida! Pode começar.", false, 1500L),
    REP_OK("Boa!", false, 700L),
    PUSHUP_LOWER("Desça mais! Dobre os cotovelos até 90°.", true, 1800L),
    EXTEND_ARMS("Estenda totalmente os braços para contar.", true, 1500L),
    KEEP_BODY_STRAIGHT("Mantenha o corpo reto, sem arquear.", true, 1800L),
    SQUAT_LOWER("Agache mais! Joelhos em 90°.", true, 1800L),
    STAND_FULLY("Suba por completo para contar.", true, 1500L),
    KEEP_TORSO_UP("Mantenha o peito erguido.", true, 1800L),
    JACK_ARMS("Levante os braços acima da cabeça.", true, 1200L),
    JACK_LEGS("Abra bem as pernas.", true, 1200L),
    SITUP_HIGHER("Suba mais o tronco, quase sentando.", true, 1800L),
    PLANK_HIPS_UP("Suba o quadril.", true, 1000L),
    PLANK_HIPS_DOWN("Abaixe o quadril.", true, 1000L),
}

enum class CameraProblem {
    NO_PERMISSION,
    NO_CAMERA,
    CAMERA_ERROR,
    MODEL_MISSING,
    NO_FRAMES,
    NOT_DETECTED,
}
