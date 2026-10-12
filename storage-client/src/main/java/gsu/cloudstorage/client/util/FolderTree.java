package gsu.cloudstorage.client.util;

import gsu.cloudstorage.api.dto.NodeDto;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Дерево папок с ленивой подгрузкой: подпапки запрашиваются при раскрытии.
 */
public final class FolderTree {

    /** Откуда брать подпапки: BrowserViewModel::loadSubfolders. */
    @FunctionalInterface
    public interface Loader {
        void load(UUID folderId, Consumer<List<NodeDto>> onLoaded);
    }

    private FolderTree() {
    }

    /** Корень опознаём по отсутствию родителя, а не по имени: на сервере он может называться как угодно. */
    public static String displayName(NodeDto node) {
        return node.parentId() == null ? "CloudDrive" : node.name();
    }

    public static TreeCell<NodeDto> createCell() {
        return new TreeCell<>() {
            @Override
            protected void updateItem(NodeDto item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    setText("📁 " + displayName(item));
                }
            }
        };
    }

    /**
     * @param excludedId папка, которую не показывать (вместе со всем, что внутри), — для диалога перемещения.
     *                   null — показывать всё.
     */
    public static TreeItem<NodeDto> createItem(NodeDto folder, Loader loader, UUID excludedId) {
        TreeItem<NodeDto> item = new TreeItem<>(folder);
        item.getChildren().add(new TreeItem<>()); // заглушка, чтобы TreeView нарисовал стрелку раскрытия
        item.expandedProperty().addListener((obs, wasExpanded, isExpanded) -> {
            if (isExpanded) {
                reloadChildren(item, loader, excludedId);
            }
        });
        return item;
    }

    /** Перезагрузить подпапки элемента, сохранив раскрытыми те, что были раскрыты. */
    public static void reloadChildren(TreeItem<NodeDto> item, Loader loader, UUID excludedId) {
        Set<UUID> expandedIds = item.getChildren().stream()
                .filter(TreeItem::isExpanded)
                .map(TreeItem::getValue)
                .filter(Objects::nonNull)
                .map(NodeDto::id)
                .collect(Collectors.toSet());

        loader.load(item.getValue().id(), folders -> {
            List<TreeItem<NodeDto>> newChildren = folders.stream()
                    .filter(folder -> !folder.id().equals(excludedId))
                    .map(folder -> createItem(folder, loader, excludedId))
                    .toList();
            item.getChildren().setAll(newChildren);

            for (TreeItem<NodeDto> child : newChildren) {
                if (expandedIds.contains(child.getValue().id())) {
                    child.setExpanded(true); // сам подгрузит своих детей через слушатель
                }
            }
        });
    }
}