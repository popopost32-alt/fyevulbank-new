package cars.fyevul;

/** Выбор коробки передач игрока (общий для клиента и логики езды; пишет его только клиент). */
final class Gearbox {
    private Gearbox() {}

    /** true — механика: передачи переключает игрок. */
    static volatile boolean manual;
    /** Игрок уже выбирал коробку (иначе при первой посадке покажем окно выбора). */
    static volatile boolean chosen;
}
