package phone.fyevul;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Картинка и управление играми. Игры живут, пока запущен клиент: телефон можно закрыть и вернуться. */
final class GameView {
    private GameView() {}

    static final int SNAKE = 0, TETRIS = 1, CARDS = 2, MERGE = 3;

    record Control(String label, int x, int y, int width, Runnable action) {}

    static final Games.Snake snake = new Games.Snake();
    static final Games.Tetris tetris = new Games.Tetris();
    static final Games.Cards cards = new Games.Cards();
    static final Games.Merge merge = new Games.Merge();

    private static final int WHITE = 0xffffffff, GREY = 0xff9aa6b8, RED = 0xffff7070, GREEN = 0xff80f0a0,
        FIELD = 0xff0a1018;
    private static final int[] PIECES = {0xff40d0f0, 0xfff0d040, 0xffb060e0, 0xff60d060, 0xfff06060,
        0xff4070f0, 0xfff09030};

    /** Открытие игры: ставим на паузу, чтобы не проиграть, пока смотришь. */
    static void open(int game) {
        if (game == SNAKE) snake.started = false;
        if (game == TETRIS) tetris.started = false;
        if (game == CARDS && cards.mine.isEmpty()) cards.deal();
    }

    static void tick(int game) {
        if (game == SNAKE) snake.tick();
        if (game == TETRIS) tetris.tick();
    }

    private static void arrow(int game, int dx, int dy) {
        if (game == SNAKE) snake.turn(dx, dy);
        else if (game == MERGE && !merge.over) merge.move(dx, dy);
        else if (game == TETRIS) {
            if (dy < 0) tetris.rotate();
            else if (dy > 0) tetris.down();
            else tetris.move(dx);
        }
    }

    static boolean key(int game, int key) {
        if (game == CARDS) return false;
        switch (key) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> arrow(game, -1, 0);
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> arrow(game, 1, 0);
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> arrow(game, 0, -1);
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> arrow(game, 0, 1);
            case GLFW.GLFW_KEY_SPACE -> {
                if (game != TETRIS) return false;
                tetris.drop();
            }
            default -> { return false; }
        }
        return true;
    }

    /** Кнопки игры, кроме «Назад». */
    static List<Control> controls(int game) {
        List<Control> list = new ArrayList<>();
        if (game == CARDS) {
            list.add(new Control("Ещё", 7, 168, 55, cards::hit));
            list.add(new Control("Хватит", 66, 168, 55, cards::stand));
        } else {
            list.add(new Control("<", 7, 168, 27, () -> arrow(game, -1, 0)));
            list.add(new Control("^", 36, 168, 27, () -> arrow(game, 0, -1)));
            list.add(new Control("v", 65, 168, 27, () -> arrow(game, 0, 1)));
            list.add(new Control(">", 94, 168, 27, () -> arrow(game, 1, 0)));
        }
        list.add(new Control(game == CARDS ? "Новая" : "Заново", 66, 190, 55, () -> {
            switch (game) {
                case SNAKE -> snake.reset();
                case TETRIS -> tetris.reset();
                case MERGE -> merge.reset();
                default -> cards.deal();
            }
        }));
        return list;
    }

    private static void text(DrawContext c, TextRenderer font, String text, int x, int y, int color) {
        c.drawCenteredTextWithShadow(font, Text.literal(text), x, y, color);
    }

    private static void banner(DrawContext c, TextRenderer font, String title, int y, int color) {
        c.getMatrices().push();
        c.getMatrices().translate(0, 0, 200);
        c.fill(14, y - 5, 114, y + 13, 0xe0101828);
        text(c, font, title, 64, y, color);
        c.getMatrices().pop();
    }

    static void draw(DrawContext c, TextRenderer font, int game) {
        switch (game) {
            case SNAKE -> snake(c, font);
            case TETRIS -> tetris(c, font);
            case CARDS -> cards(c, font);
            default -> merge(c, font);
        }
    }

    private static void snake(DrawContext c, TextRenderer font) {
        text(c, font, "Змей", 64, 30, WHITE);
        text(c, font, "Счёт " + snake.score + "  Рекорд " + snake.best, 64, 41, GREY);
        c.fill(8, 52, 120, 164, FIELD);
        cell(c, snake.food, 1, 0xffff5050);
        boolean head = true;
        for (int part : snake.body) {
            cell(c, part, 0, head ? 0xffc8ff70 : 0xff55c855);
            head = false;
        }
        if (snake.over) banner(c, font, "Конец игры", 102, RED);
        else if (!snake.started) banner(c, font, "Жми стрелку", 80, GREEN);
    }

    private static void cell(DrawContext c, int at, int inset, int color) {
        int x = 8 + 8 * (at % Games.Snake.SIZE), y = 52 + 8 * (at / Games.Snake.SIZE);
        c.fill(x + inset, y + inset, x + 7 - inset, y + 7 - inset, color);
    }

    private static void block(DrawContext c, int x, int y, int color) {
        c.fill(x, y, x + 6, y + 6, color);
        c.fill(x, y, x + 6, y + 1, 0x60ffffff);
    }

    private static void tetris(DrawContext c, TextRenderer font) {
        text(c, font, "Тетри", 64, 30, WHITE);
        c.fill(10, 52, 80, 164, FIELD);
        for (int i = 0; i < Games.Tetris.W * Games.Tetris.H; i++) {
            if (tetris.board[i] != 0) {
                block(c, 10 + 7 * (i % Games.Tetris.W), 52 + 7 * (i / Games.Tetris.W), PIECES[tetris.board[i] - 1]);
            }
        }
        if (!tetris.over) {
            for (int[] cell : tetris.cells) {
                block(c, 10 + 7 * (tetris.px + cell[0]), 52 + 7 * (tetris.py + cell[1]), PIECES[tetris.piece]);
            }
        }
        text(c, font, "Далее", 101, 52, GREY);
        for (int[] cell : Games.Tetris.SHAPES[tetris.next]) {
            block(c, 87 + 7 * cell[0], 64 + 7 * cell[1], PIECES[tetris.next]);
        }
        text(c, font, "Счёт", 101, 88, GREY);
        text(c, font, String.valueOf(tetris.score), 101, 98, WHITE);
        text(c, font, "Линии", 101, 112, GREY);
        text(c, font, String.valueOf(tetris.lines), 101, 122, WHITE);
        text(c, font, "Рекорд", 101, 136, GREY);
        text(c, font, String.valueOf(tetris.best), 101, 146, WHITE);
        if (tetris.over) banner(c, font, "Конец игры", 102, RED);
        else if (!tetris.started) banner(c, font, "Жми стрелку", 102, GREEN);
    }

    private static void merge(DrawContext c, TextRenderer font) {
        text(c, font, "4092", 64, 30, WHITE);
        text(c, font, "Счёт " + merge.score + "  Рекорд " + merge.best, 64, 41, GREY);
        c.fill(7, 52, 121, 166, FIELD);
        for (int i = 0; i < 16; i++) {
            int x = 9 + 28 * (i % 4), y = 54 + 28 * (i / 4), value = merge.grid[i];
            c.fill(x, y, x + 26, y + 26, value == 0 ? 0xff1b2838 : tile(value));
            if (value != 0) text(c, font, String.valueOf(value), x + 13, y + 9, WHITE);
        }
        if (merge.over) banner(c, font, "Ходов нет", 102, RED);
        else if (merge.won) banner(c, font, "Победа!", 102, GREEN);
    }

    private static int tile(int value) {
        int[] colors = {0xff4a5a70, 0xff3d6f8f, 0xff2f8f8a, 0xff3a9a5a, 0xff7a9a30, 0xffb08a20,
            0xffc86a28, 0xffd04a38, 0xffc03868, 0xff9a3a98, 0xff6a48c0, 0xffd8a800};
        return colors[Math.min(colors.length, Integer.numberOfTrailingZeros(value)) - 1];
    }

    private static void cards(DrawContext c, TextRenderer font) {
        text(c, font, "22", 64, 30, WHITE);
        boolean done = cards.result != 0;
        text(c, font, "Дилер: " + (done ? String.valueOf(Games.Cards.sum(cards.dealer)) : "?"), 64, 43, GREY);
        hand(c, font, cards.dealer, 54, !done);
        String status = switch (cards.result) {
            case Games.Cards.WIN -> "Победа!";
            case Games.Cards.LOSE -> "Проигрыш";
            case Games.Cards.DRAW -> "Ничья";
            default -> "Набери 22";
        };
        text(c, font, status, 64, 89, cards.result == Games.Cards.LOSE ? RED : done ? GREEN : GREY);
        hand(c, font, cards.mine, 102, false);
        text(c, font, "Ты: " + Games.Cards.sum(cards.mine), 64, 134, WHITE);
        text(c, font, "Побед " + cards.wins + " · пораж. " + cards.losses, 64, 152, GREY);
    }

    private static void hand(DrawContext c, TextRenderer font, List<Integer> hand, int y, boolean hide) {
        int step = hand.size() < 2 ? 0 : Math.min(22, 88 / (hand.size() - 1));
        int left = 64 - (20 + step * (hand.size() - 1)) / 2;
        for (int i = 0; i < hand.size(); i++) {
            int x = left + step * i, card = hand.get(i);
            c.getMatrices().push();
            c.getMatrices().translate(0, 0, i * 2);
            boolean closed = hide && i > 0; // у дилера до конца видна одна карта
            c.fill(x, y, x + 20, y + 28, 0xff101014);
            c.fill(x + 1, y + 1, x + 19, y + 27, closed ? 0xff385977 : 0xfff4f4f4);
            if (!closed) {
                String rank = new String[] {"A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"}[card / 4];
                int color = card % 4 < 2 ? 0xffd02030 : 0xff202028;
                c.drawText(font, rank, x + 3, y + 3, color, false);
                c.drawText(font, new String[] {"♥", "♦", "♠", "♣"}[card % 4], x + 9, y + 16, color, false);
            }
            c.getMatrices().pop();
        }
    }
}
