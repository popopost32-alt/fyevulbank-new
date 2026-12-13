package phone.fyevul;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Правила четырёх игр. Без классов Minecraft. */
final class Games {
    private Games() {}

    static final Random RANDOM = new Random();

    /** Змейка на поле 14×14. Начинает двигаться после первого нажатия. */
    static final class Snake {
        static final int SIZE = 14;
        final ArrayDeque<Integer> body = new ArrayDeque<>(); // первая клетка — голова
        int food, score, best;
        boolean over, started;
        private int dx, dy, movedX, movedY, wait;

        Snake() { reset(); }

        void reset() {
            int head = SIZE * (SIZE / 2) + 5;
            body.clear();
            body.add(head);
            body.add(head - 1);
            body.add(head - 2);
            dx = movedX = 1;
            dy = movedY = 0;
            score = wait = 0;
            over = started = false;
            placeFood();
        }

        void turn(int x, int y) {
            if (over) return;
            started = true;
            if (x != -movedX || y != -movedY) { dx = x; dy = y; } // назад развернуться нельзя
        }

        void tick() {
            if (over || !started || ++wait < Math.max(2, 5 - score / 5)) return;
            wait = 0;
            step();
        }

        void step() {
            int head = body.peekFirst();
            int x = head % SIZE + dx, y = head / SIZE + dy;
            movedX = dx;
            movedY = dy;
            int next = y * SIZE + x;
            boolean eats = next == food;
            // в клетку хвоста можно: он в этот ход уходит
            if (x < 0 || y < 0 || x >= SIZE || y >= SIZE
                    || body.contains(next) && (eats || next != body.peekLast())) {
                over = true;
                return;
            }
            if (!eats) body.removeLast();
            body.addFirst(next);
            if (eats) {
                best = Math.max(best, ++score);
                placeFood();
            }
        }

        private void placeFood() {
            List<Integer> free = new ArrayList<>();
            for (int i = 0; i < SIZE * SIZE; i++) if (!body.contains(i)) free.add(i);
            if (free.isEmpty()) over = true;
            else food = free.get(RANDOM.nextInt(free.size()));
        }
    }

    /** Тетрис на поле 10×16. */
    static final class Tetris {
        static final int W = 10, H = 16;
        private static final int[] BOX = {4, 4, 3, 3, 3, 3, 3};
        static final int[][][] SHAPES = {
            {{0, 1}, {1, 1}, {2, 1}, {3, 1}}, {{1, 0}, {2, 0}, {1, 1}, {2, 1}},
            {{1, 0}, {0, 1}, {1, 1}, {2, 1}}, {{1, 0}, {2, 0}, {0, 1}, {1, 1}},
            {{0, 0}, {1, 0}, {1, 1}, {2, 1}}, {{0, 0}, {0, 1}, {1, 1}, {2, 1}},
            {{2, 0}, {0, 1}, {1, 1}, {2, 1}}};
        final int[] board = new int[W * H]; // 0 — пусто, иначе номер фигуры + 1
        int piece, next, px, py, lines, score, best;
        int[][] cells;
        boolean over, started;
        private int wait;

        Tetris() { reset(); }

        void reset() {
            java.util.Arrays.fill(board, 0);
            lines = score = wait = 0;
            over = started = false;
            next = RANDOM.nextInt(SHAPES.length);
            spawn();
        }

        private void spawn() {
            piece = next;
            next = RANDOM.nextInt(SHAPES.length);
            cells = SHAPES[piece];
            px = 3;
            py = 0;
            if (!fits(cells, px, py)) over = true;
        }

        private boolean fits(int[][] shape, int atX, int atY) {
            for (int[] cell : shape) {
                int x = atX + cell[0], y = atY + cell[1];
                if (x < 0 || x >= W || y < 0 || y >= H || board[y * W + x] != 0) return false;
            }
            return true;
        }

        private boolean act() {
            if (over) return false;
            started = true;
            return true;
        }

        void move(int by) {
            if (act() && fits(cells, px + by, py)) px += by;
        }

        void rotate() {
            if (!act() || piece == 1) return; // квадрат не вращается
            int[][] turned = new int[4][];
            for (int i = 0; i < 4; i++) turned[i] = new int[] {BOX[piece] - 1 - cells[i][1], cells[i][0]};
            for (int kick : new int[] {0, -1, 1, -2, 2}) {
                if (fits(turned, px + kick, py)) {
                    cells = turned;
                    px += kick;
                    return;
                }
            }
        }

        void down() {
            if (!act()) return;
            if (fits(cells, px, py + 1)) py++;
            else lock();
        }

        void drop() {
            if (!act()) return;
            while (fits(cells, px, py + 1)) { py++; score += 2; }
            lock();
        }

        void tick() {
            if (over || !started || ++wait < Math.max(2, 12 - lines / 5)) return;
            wait = 0;
            down();
        }

        private void lock() {
            for (int[] cell : cells) board[(py + cell[1]) * W + px + cell[0]] = piece + 1;
            int cleared = 0;
            for (int y = 0; y < H; y++) {
                boolean full = true;
                for (int x = 0; x < W; x++) full &= board[y * W + x] != 0;
                if (!full) continue;
                System.arraycopy(board, 0, board, W, y * W);
                java.util.Arrays.fill(board, 0, W, 0);
                cleared++;
            }
            lines += cleared;
            score += new int[] {0, 100, 300, 500, 800}[cleared];
            best = Math.max(best, score);
            spawn();
        }
    }

    /** «4092»: одинаковые плитки складываются, победа на плитке 4096. */
    static final class Merge {
        static final int GOAL = 4096;
        final int[] grid = new int[16];
        int score, best;
        boolean over, won;

        Merge() { reset(); }

        void reset() {
            java.util.Arrays.fill(grid, 0);
            score = 0;
            over = won = false;
            add();
            add();
        }

        private void add() {
            List<Integer> free = new ArrayList<>();
            for (int i = 0; i < 16; i++) if (grid[i] == 0) free.add(i);
            if (!free.isEmpty()) grid[free.get(RANDOM.nextInt(free.size()))] = RANDOM.nextInt(10) == 0 ? 4 : 2;
        }

        boolean move(int dx, int dy) {
            boolean changed = false;
            for (int line = 0; line < 4; line++) {
                int[] at = new int[4], result = new int[4];
                for (int k = 0; k < 4; k++) { // k = 0 — край, к которому сдвигаем
                    at[k] = dx != 0 ? line * 4 + (dx < 0 ? k : 3 - k) : (dy < 0 ? k : 3 - k) * 4 + line;
                }
                int size = 0;
                boolean merged = false;
                for (int k = 0; k < 4; k++) {
                    int value = grid[at[k]];
                    if (value == 0) continue;
                    if (size > 0 && !merged && result[size - 1] == value) {
                        result[size - 1] = value * 2;
                        score += value * 2;
                        won |= value * 2 >= GOAL;
                        merged = true;
                    } else {
                        result[size++] = value;
                        merged = false;
                    }
                }
                for (int k = 0; k < 4; k++) {
                    changed |= grid[at[k]] != result[k];
                    grid[at[k]] = result[k];
                }
            }
            if (changed) {
                add();
                best = Math.max(best, score);
                over = !canMove();
            }
            return changed;
        }

        private boolean canMove() {
            for (int i = 0; i < 16; i++) {
                if (grid[i] == 0 || i % 4 < 3 && grid[i] == grid[i + 1] || i < 12 && grid[i] == grid[i + 4]) return true;
            }
            return false;
        }
    }

    /** «22»: как «21», но цель — 22, а дилер добирает до 18. Карта = достоинство * 4 + масть. */
    static final class Cards {
        static final int TARGET = 22, DEALER_STOPS = 18;
        static final int WIN = 1, LOSE = 2, DRAW = 3;
        final List<Integer> mine = new ArrayList<>(), dealer = new ArrayList<>();
        int result, wins, losses; // result == 0 — партия идёт

        /** Туз — 11 или 1, картинки — по 10. */
        static int sum(List<Integer> hand) {
            int total = 0, aces = 0;
            for (int card : hand) {
                int rank = card / 4;
                if (rank == 0) aces++;
                total += rank == 0 ? 11 : Math.min(10, rank + 1);
            }
            while (total > TARGET && aces-- > 0) total -= 10;
            return total;
        }

        private static int draw() { return RANDOM.nextInt(52); }

        void deal() {
            mine.clear();
            dealer.clear();
            result = 0;
            for (int i = 0; i < 2; i++) { mine.add(draw()); dealer.add(draw()); }
            if (sum(mine) == TARGET) stand();
        }

        void hit() {
            if (result != 0) return;
            mine.add(draw());
            if (sum(mine) > TARGET) finish();
            else if (sum(mine) == TARGET) stand();
        }

        void stand() {
            if (result != 0) return;
            while (sum(dealer) < DEALER_STOPS) dealer.add(draw());
            finish();
        }

        private void finish() {
            int me = sum(mine), other = sum(dealer);
            if (me > TARGET || other <= TARGET && other > me) { result = LOSE; losses++; }
            else if (other > TARGET || me > other) { result = WIN; wins++; }
            else result = DRAW;
        }
    }
}
