package dev.kuonrei;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class SayoriBook {
    private static final String TITLE = "千年虫";
    private static final String AUTHOR = "八云纱世里";
    private static final String ARTICLE_ID = "cv54445234";
    private static final String ARTICLE_KEY = "kuonreicraft:article";
    private static final String ARTICLE_URL = "https://www.bilibili.com/read/" + ARTICLE_ID + "/";
    private static final String COMMENT_URL = ARTICLE_URL + "#reply323735208481";
    private static final String PAGE_RESOURCE = "/data/kuonreicraft/book/" + ARTICLE_ID + ".json";

    private SayoriBook() {}

    public static ItemStack create() {
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        stack.set(DataComponents.RARITY, Rarity.RARE);
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough(TITLE), AUTHOR, 0, Pages.CONTENT, true));
        CompoundTag article = new CompoundTag();
        article.putString(ARTICLE_KEY, ARTICLE_ID);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(article));
        return stack;
    }

    public static boolean isArticle(ItemStack stack) {
        return stack.is(Items.WRITTEN_BOOK) && ARTICLE_ID.equals(
                stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString(ARTICLE_KEY));
    }

    private static List<Filterable<Component>> loadPages() {
        List<Filterable<Component>> pages = new ArrayList<>();
        // Bundled classpath data: this doesn't depend on the client resource manager or network.
        try (var stream = SayoriBook.class.getResourceAsStream(PAGE_RESOURCE)) {
            if (stream == null) {
                throw new IOException("Missing book resource " + PAGE_RESOURCE);
            }
            var reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
            var source = JsonParser.parseReader(reader).getAsJsonArray();
            // Reserve the last page for the reader's comment and source links.
            if (source.isEmpty() || source.size() >= WritableBookContent.MAX_PAGES) {
                throw new IOException("Invalid article page count: " + source.size());
            }
            for (JsonElement entry : source) {
                var page = ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, entry).getOrThrow();
                pages.add(Filterable.passThrough(page));
            }
        } catch (IOException | RuntimeException exception) {
            LogUtils.getLogger().warn("Could not load bundled article {}; using links only", ARTICLE_ID, exception);
            pages.clear();
        }
        pages.add(Filterable.passThrough(endPage(!pages.isEmpty())));
        return List.copyOf(pages);
    }

    private static Component endPage(boolean hasArticle) {
        return Component.literal("读者评论\n\n").append("久远澪00：\n")
                .append("原来是这样...我一切都悟了...\n\n")
                .append(link("查看原评论", COMMENT_URL)).append("\n\n")
                .append(hasArticle ? "原文图片请在线查看。\n" : "离线正文未收录。\n")
                .append(link("阅读 B 站原文", ARTICLE_URL));
    }

    private static MutableComponent link(String label, String url) {
        return Component.literal(label).withStyle(style -> style.withColor(ChatFormatting.DARK_BLUE)
                .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url)));
    }

    private static final class Pages {
        private static final List<Filterable<Component>> CONTENT = loadPages();
    }
}
