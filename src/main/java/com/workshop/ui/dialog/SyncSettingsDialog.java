package com.workshop.ui.dialog;

import com.workshop.service.ServiceException;
import com.workshop.service.SyncService;
import com.workshop.sync.RemoteSnapshotInfo;
import com.workshop.service.SyncConflict;
import com.workshop.sync.SyncConflictException;
import com.workshop.sync.SyncStatus;

import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;

/** Settings → Sync: folder path, passphrase, push/pull with LWW confirm. */
public final class SyncSettingsDialog {

    private SyncSettingsDialog() {}

    public static void show(Window owner, SyncService syncService, Runnable onDataReplaced) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Sync");
        dialog.initOwner(owner);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        TextField folderField = new TextField();
        folderField.setPromptText("Folder shared by Dropbox, Syncthing, Drive, …");
        folderField.setEditable(false);
        Button browse = new Button("Browse…");
        PasswordField passphrase = new PasswordField();
        passphrase.setPromptText("Passphrase (min 8 characters)");
        PasswordField confirm = new PasswordField();
        confirm.setPromptText("Confirm passphrase (first setup)");
        Label statusLabel = new Label();
        statusLabel.setWrapText(true);
        Label errorLabel = FormDialogSupport.createErrorLabel();

        Button saveFolder = new Button("Save folder");
        Button push = new Button("Push");
        Button pull = new Button("Pull");

        Runnable refreshStatus =
                () -> {
                    SyncStatus status = syncService.status();
                    folderField.setText(status.folderPath().orElse(""));
                    StringBuilder sb = new StringBuilder();
                    sb.append("Provider: ").append(status.providerId());
                    status.lastSnapshotId()
                            .ifPresent(id -> sb.append("\nLast snapshot: ").append(id));
                    status.lastPushAt().ifPresent(t -> sb.append("\nLast push: ").append(t));
                    status.lastPullAt().ifPresent(t -> sb.append("\nLast pull: ").append(t));
                    if (status.configured()) {
                        try {
                            syncService
                                    .peekRemote()
                                    .ifPresent(
                                            remote ->
                                                    sb.append("\nRemote: ")
                                                            .append(remote.snapshotId())
                                                            .append(" @ ")
                                                            .append(remote.exportedAt()));
                        } catch (ServiceException ex) {
                            sb.append("\nRemote: ").append(ex.getMessage());
                        }
                    } else {
                        sb.append("\nChoose and save a sync folder to begin.");
                    }
                    statusLabel.setText(sb.toString());
                };

        browse.setOnAction(
                e -> {
                    DirectoryChooser chooser = new DirectoryChooser();
                    chooser.setTitle("Sync folder");
                    var selected = chooser.showDialog(dialog.getOwner());
                    if (selected != null) {
                        folderField.setText(selected.getAbsolutePath());
                    }
                });

        saveFolder.setOnAction(
                e -> {
                    errorLabel.setText("");
                    try {
                        String path = folderField.getText();
                        if (path == null || path.isBlank()) {
                            errorLabel.setText("Choose a sync folder.");
                            return;
                        }
                        syncService.configureFolder(Path.of(path));
                        refreshStatus.run();
                    } catch (ServiceException ex) {
                        errorLabel.setText(ex.getMessage());
                    }
                });

        push.setOnAction(
                e ->
                        runSync(
                                dialog,
                                errorLabel,
                                passphrase,
                                confirm,
                                true,
                                syncService,
                                onDataReplaced,
                                refreshStatus));
        pull.setOnAction(
                e ->
                        runSync(
                                dialog,
                                errorLabel,
                                passphrase,
                                confirm,
                                false,
                                syncService,
                                onDataReplaced,
                                refreshStatus));

        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(8);
        form.setPadding(new Insets(12));
        form.add(new Label("Sync folder"), 0, 0);
        form.add(folderField, 1, 0);
        GridPane.setHgrow(folderField, Priority.ALWAYS);
        form.add(browse, 2, 0);
        form.add(saveFolder, 1, 1);
        form.add(new Label("Passphrase"), 0, 2);
        form.add(passphrase, 1, 2, 2, 1);
        form.add(new Label("Confirm"), 0, 3);
        form.add(confirm, 1, 3, 2, 1);
        form.add(new Label("Status"), 0, 4);
        form.add(statusLabel, 1, 4, 2, 1);
        form.add(push, 1, 5);
        form.add(pull, 2, 5);
        FormDialogSupport.addErrorRow(form, 6, errorLabel);

        Label help =
                new Label(
                        "Same passphrase on every device. It is never stored in the sync folder — "
                                + "only an encrypted snapshot is. Cloud-account sync can plug in later "
                                + "using the same snapshot format.");
        help.setWrapText(true);
        help.setMaxWidth(480);

        dialog.getDialogPane().setContent(new javafx.scene.layout.VBox(10, help, form));
        dialog.getDialogPane().setPrefWidth(560);
        refreshStatus.run();
        dialog.showAndWait();
    }

    private static void runSync(
            Dialog<?> dialog,
            Label errorLabel,
            PasswordField passphrase,
            PasswordField confirm,
            boolean push,
            SyncService syncService,
            Runnable onDataReplaced,
            Runnable refreshStatus) {
        errorLabel.setText("");
        char[] pass = passphrase.getText().toCharArray();
        char[] conf = confirm.getText().toCharArray();
        try {
            if (pass.length < 8) {
                errorLabel.setText("Passphrase must be at least 8 characters.");
                return;
            }
            Optional<RemoteSnapshotInfo> remote = syncService.peekRemote();
            if (push && remote.isEmpty() && conf.length > 0 && !Arrays.equals(pass, conf)) {
                errorLabel.setText("Passphrase confirmation does not match.");
                return;
            }
            if (push && remote.isEmpty() && conf.length == 0) {
                errorLabel.setText("Confirm the passphrase when creating the first snapshot.");
                return;
            }
            try {
                if (push) {
                    syncService.push(pass, false);
                } else {
                    syncService.pull(pass, false);
                    onDataReplaced.run();
                }
            } catch (SyncConflict conflict) {
                Alert confirmAlert = new Alert(Alert.AlertType.CONFIRMATION);
                confirmAlert.initOwner(dialog.getOwner());
                confirmAlert.setTitle("Confirm sync");
                confirmAlert.setHeaderText(conflict.getMessage());
                confirmAlert.setContentText(
                        conflict.kind() == SyncConflictException.Kind.REMOTE_NEWER
                                ? "Overwrite the remote snapshot with this device?"
                                : "Replace local calendars and projects with the remote snapshot? "
                                        + "A backup is kept under ~/.workshop/backups/.");
                Optional<ButtonType> answer = confirmAlert.showAndWait();
                if (answer.isEmpty() || answer.get() != ButtonType.OK) {
                    return;
                }
                if (push) {
                    syncService.push(pass, true);
                } else {
                    syncService.pull(pass, true);
                    onDataReplaced.run();
                }
            }
            refreshStatus.run();
            errorLabel.setText(push ? "Push complete." : "Pull complete.");
        } catch (ServiceException ex) {
            errorLabel.setText(ex.getMessage());
        } finally {
            Arrays.fill(pass, '\0');
            Arrays.fill(conf, '\0');
            passphrase.clear();
            confirm.clear();
        }
    }
}
