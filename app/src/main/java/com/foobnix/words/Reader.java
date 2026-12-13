package com.foobnix.words;

import android.app.Activity;

import com.foobnix.pdf.info.wrapper.DocumentController;

import java.io.File;
import java.lang.ref.WeakReference;

public class Reader {

    private static WeakReference<DocumentController> current = new WeakReference<DocumentController>(null);

    public static void opened(final DocumentController controller) {
        current = new WeakReference<DocumentController>(controller);
        final File book = controller.getCurrentBook();
        UnknownWords.get().setActiveBook(book == null ? "" : book.getPath(), controller.getTitle());
    }

    public static DocumentController get() {
        final DocumentController controller = current.get();
        if (controller == null) {
            return null;
        }
        final Activity activity = controller.getActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return null;
        }
        return controller;
    }
}
