package gsu.cloudstorage.client.transfer;

import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;

import java.net.URL;

/**
 * Музыка из лифта на время больших загрузок.
 * start()/stop() вызываются парами на каждую большую загрузку; музыка играет,
 * пока идёт хотя бы одна И музыка включена в настройках.
 * Все методы — только из FX-потока.
 */
public class ElevatorMusic {

    private static final String RESOURCE = "/sound/elevator.mp3";
    private static final double VOLUME = 0.4;

    private MediaPlayer player;
    private int activeUploads;
    private boolean enabled;

    public ElevatorMusic(boolean enabled) {
        this.enabled = enabled;
    }

    /** Включить/выключить музыку. Действует сразу, в том числе посреди загрузки. */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            if (player != null) {
                player.stop();
            }
        } else if (activeUploads > 0) {
            play(); // включили обратно, пока большая загрузка ещё идёт
        }
    }

    /** Началась ещё одна большая загрузка. */
    public void start() {
        activeUploads++;
        if (activeUploads == 1 && enabled) {
            play();
        }
    }

    /** Одна из больших загрузок закончилась (успешно, с ошибкой или отменена). */
    public void stop() {
        if (activeUploads == 0) {
            return;
        }
        activeUploads--;
        if (activeUploads == 0 && player != null) {
            player.stop(); // stop, а не pause: следующая загрузка начнёт трек сначала
        }
    }

    /** Освободить плеер при закрытии приложения. */
    public void dispose() {
        if (player != null) {
            player.dispose();
            player = null;
        }
        activeUploads = 0;
    }

    private void play() {
        try {
            if (player == null) {
                URL url = getClass().getResource(RESOURCE);
                if (url == null) {
                    System.err.println("Музыка из лифта не найдена: " + RESOURCE);
                    return;
                }
                player = new MediaPlayer(new Media(url.toExternalForm()));
                player.setCycleCount(MediaPlayer.INDEFINITE); // по кругу, пока не остановим
                player.setVolume(VOLUME);
            }
            player.play(); // если уже играет — ничего не происходит
        } catch (RuntimeException e) {
            // Нет звуковой карты или кодека: загрузка важнее музыки, просто молчим.
            System.err.println("Не удалось включить музыку: " + e.getMessage());
        }
    }
}