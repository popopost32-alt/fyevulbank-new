package oil.fyevul;

import java.util.Random;

/**
 * Мини-игра «свари как надо»: держать температуру в зелёной зоне огнём и не дать
 * давлению дойти до предела. Без классов Minecraft.
 */
final class Cooking {
    static final int IDLE = 0, COOKING = 1, DONE = 2, BURNT = 3, BURST = 4, COLD = 5;
    static final int NEEDED = 200, LIMIT = 900, MAX_BURNER = 10;
    // порядок: асфальт, дизель, керосин, топливо, битум, резина
    static final int[] TARGET = {350, 300, 220, 130, 420, 160}, HALF = {30, 22, 25, 25, 20, 18};

    private final Random random = new Random();
    final int kind;
    int state, burner, progress, time, hot, offset, result;
    float temp = 20, pressure;
    private int shift;

    Cooking(int kind) { this.kind = kind; }

    void start() {
        state = COOKING;
        temp = 20;
        pressure = 0;
        burner = progress = time = hot = offset = result = 0;
        shift = 100;
    }

    void burner(int by) { burner = Math.max(0, Math.min(MAX_BURNER, burner + by)); }

    void valve() {
        pressure = Math.max(0, pressure - 40);
        temp -= 15;
    }

    void tick() {
        if (state != COOKING) return;
        time++;
        if (--shift <= 0) { // сырьё неоднородное: температура «уплывает»
            offset = random.nextInt(101) - 50;
            shift = 60 + random.nextInt(60);
        }
        temp += (20 + burner * 50 + offset - temp) * 0.03f;
        int target = TARGET[kind], half = HALF[kind];
        boolean good = Math.abs(temp - target) <= half;
        if (good) progress++;
        if (hot > 0 || good) hot++;
        if (temp > target - half) pressure += 0.42f + Math.max(0, temp - target - half) * 0.01f;
        else pressure = Math.max(0, pressure - 0.3f);
        if (temp > target + half + 90) state = BURNT;
        else if (pressure >= 100) state = BURST;
        else if (progress >= NEEDED) {
            state = DONE;
            result = 500 + 300 * progress / hot; // чем ровнее держал, тем больше выход
        } else if (time >= LIMIT) state = COLD;
    }
}
