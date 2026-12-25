package com.limelight.overlay;

/** Where the on-screen controls send their input. */
public interface InputSink {
    void key(int virtualKey, boolean down);

    /** Buttons are numbered like {@link com.limelight.nvstream.input.MouseButtonPacket}. */
    void mouseButton(int button, boolean down);

    void mouseMove(int dx, int dy);

    /** 120 is one notch of a wheel. Positive values scroll up and to the right. */
    void scroll(int vertical, int horizontal);

    void gamepad(int buttons, byte leftTrigger, byte rightTrigger,
                 short leftX, short leftY, short rightX, short rightY);

    /** One of the APP_ codes of {@link InputCodes}. */
    void app(int code);
}
