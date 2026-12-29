package dev.kuonrei.client;

import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLPaths;

public final class HintSettingsScreen extends Screen {
    private static final Path FILE=FMLPaths.CONFIGDIR.get().resolve("kuonreicraft-hints.json");
    private static final Gson JSON=new Gson();
    public static final class Options {
        public boolean immersive, errors=true, bubbles=true, flavor=true, meter=true;
        public int details; // automatic, always, minimal
    }
    private static final Options SETTINGS=load();
    public static Options settings(){return SETTINGS;}
    private static Options load(){
        if (Files.exists(FILE)) try {
            Options o=JSON.fromJson(Files.readString(FILE),Options.class);
            if(o!=null){o.details=Math.clamp(o.details,0,2);return o;}
        } catch(IOException | RuntimeException e){LogUtils.getLogger().warn("Invalid gameplay hints file; using defaults");}
        return new Options();
    }
    private final Screen parent;
    private static Component tr(String key,Object... args){return Component.translatable("hint.kuonreicraft.ui."+key,args);}
    public HintSettingsScreen(Screen parent){super(tr("title"));this.parent=parent;}
    private void row(int index,String key,Component value,Runnable change){
        int w=Math.min(width-18,326);
        var b=Button.builder(tr(key,value),button->{
            change.run();
            try{Files.writeString(FILE,JSON.toJson(SETTINGS));}
            catch(IOException ex){LogUtils.getLogger().warn("Could not save gameplay hints");}
            rebuildWidgets();
        }).bounds((width-w)/2,Math.max(27,(height-170)/2)+index*23,w,20).build();
        b.active=!SETTINGS.immersive || index<=1;
        addRenderableWidget(b);
    }
    private Component flag(boolean on){return Component.translatable(on?"options.on":"options.off");}
    @Override protected void init(){
        Options o=SETTINGS;
        row(0,"details",tr("mode."+o.details),()->o.details=(o.details+1)%3);
        row(1,"immersive",flag(o.immersive),()->o.immersive=!o.immersive);
        row(2,"errors",flag(o.errors && !o.immersive),()->o.errors=!o.errors);
        row(3,"bubbles",flag(o.bubbles && !o.immersive),()->o.bubbles=!o.bubbles);
        row(4,"flavor",flag(o.flavor && !o.immersive),()->o.flavor=!o.flavor);
        row(5,"meter",flag(o.meter && !o.immersive),()->o.meter=!o.meter);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE,b->onClose())
            .bounds(width/2-75,Math.max(27,(height-170)/2)+145,150,20).build());
    }
    @Override public void render(GuiGraphics gui,int x,int y,float delta){
        super.render(gui,x,y,delta);
        gui.drawCenteredString(font,title,width/2,Math.max(8,(height-170)/2-18),0xffffff);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
}
