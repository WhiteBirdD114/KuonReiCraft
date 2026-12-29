package dev.kuonrei.client.live;

import static dev.kuonrei.client.live.LiveReminders.tr;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Client-only config screen, reachable from the Mods menu or a local chat link. */
final class LiveSettingsScreen extends Screen {
    private final Screen parent;
    private boolean sources;
    private Button badge;
    private String address, number, error;
    private int left, top, span, half;
    LiveSettingsScreen(Screen parent){
        super(tr("title"));
        this.parent=parent;
        address=LiveReminders.settings().source;
        number=Long.toString(LiveReminders.settings().room);
    }
    private Button button(int x,int y,int w,Component text,Runnable click){
        return addRenderableWidget(Button.builder(text,b->click.run()).bounds(x,y,w,20).build());
    }
    private void choice(int col,int row,Component text,Runnable click){
        button(left+col*(half+6),top+row*24,half,text,()->{click.run();rebuildWidgets();});
    }
    private Component on(boolean value){return Component.translatable(value?"options.on":"options.off");}
    private static int next(int value,int... values){
        for(int i=0;i<values.length;i++)if(value==values[i])return values[(i+1)%values.length];
        return values[0];
    }
    @Override protected void init(){
        var s=LiveReminders.settings();
        span=Math.min(width-24,400);half=(span-6)/2;left=(width-span)/2;top=Math.max(23,(height-(sources?184:212))/2);
        badge=null;
        if(!sources){
            button(left,top,span,tr("enabled",on(s.enabled)),()->{
                s.enabled=!s.enabled;persist(false);rebuildWidgets();
            });
            choice(0,1,tr("lead",s.leadMinutes==0?on(false):tr("minutes",s.leadMinutes)),()->{
                s.leadMinutes=next(s.leadMinutes,0,5,10,15,30,60);persist(false);
            });
            choice(1,1,tr("join",on(s.joinNotice)),()->{s.joinNotice=!s.joinNotice;persist(false);});
            choice(0,2,tr("check",on(s.checkRoom)),()->{s.checkRoom=!s.checkRoom;persist(false);});
            choice(1,2,tr("poll",s.pollMinutes),()->{s.pollMinutes=next(s.pollMinutes,1,3,5,10,15);persist(false);});
            choice(0,3,tr("display",tr("style."+s.display)),()->{s.display=(s.display+1)%3;saveOnly();});
            choice(1,3,tr("playful",on(s.playful)),()->{s.playful=!s.playful;saveOnly();});
            choice(0,4,tr("sound",tr("sound."+s.sound)),()->{s.sound=(s.sound+1)%3;saveOnly();});
            addRenderableWidget(new AbstractSliderButton(left+half+6,top+96,half,20,tr("volume",s.volume),s.volume/100.0){
                @Override protected void updateMessage(){setMessage(tr("volume",Math.round(value*100)));}
                @Override protected void applyValue(){s.volume=(int)Math.round(value*100);}
            });
            choice(0,5,tr("sources"),()->{saveOnly();sources=true;});
            button(left+half+6,top+120,half,tr("test"),()->LiveReminders.notifyPlayer(tr("sample"),tr("sampleText"),true));
            badge=button(left,top+144,half,tr("claimButton"),()->{
                LiveReminders.claimBadge();badge.active=LiveReminders.canClaimBadge();
            });
            badge.setTooltip(Tooltip.create(tr("claimHint")));
            badge.active=LiveReminders.canClaimBadge();
            button(left+half+6,top+144,half,tr("hintSettings"),()->
                minecraft.setScreen(new dev.kuonrei.client.HintSettingsScreen(this)));
            button(left,top+185,span,CommonComponents.GUI_DONE,this::onClose);
        }else{
            var input=addRenderableWidget(new EditBox(font,left,top+15,span,20,tr("url")));
            input.setMaxLength(1024);input.setValue(address);input.moveCursorToStart(false);
            input.setResponder(v->{address=v;error=null;});
            var room=addRenderableWidget(new EditBox(font,left,top+55,span,20,tr("room")));
            room.setMaxLength(16);room.setFilter(v->v.matches("[0-9]*"));room.setValue(number);
            room.setResponder(v->{number=v;error=null;});
            choice(0,4,tr("reset"),()->{address=LiveSettings.WIKI+"?action=raw";number=Long.toString(LiveSettings.DEFAULT_ROOM);error=null;});
            button(left+half+6,top+96,half,tr("refresh"),()->applySource(true));
            button(left,top+161,half,CommonComponents.GUI_CANCEL,this::onClose);
            button(left+half+6,top+161,half,CommonComponents.GUI_DONE,()->{if(applySource(false))onClose();});
        }
    }
    @Override public void tick(){
        super.tick();
        if(badge!=null)badge.active=LiveReminders.canClaimBadge();
    }
    private boolean applySource(boolean refresh){
        var s=LiveReminders.settings();
        if(!LiveFeed.validSource(address.trim()) || address.trim().length()>1024){error="badUrl";return false;}
        if(!number.matches("[1-9][0-9]{0,15}")){error="badRoom";return false;}
        long id=Long.parseLong(number);
        if(s.room!=id){s.lastLive=s.lastSoon=s.lastDue="";s.mutedUntil=s.mutedStart=0;}
        s.source=address.trim();s.room=id;
        persist(refresh);
        return error==null;
    }
    private void persist(boolean refresh){error=LiveReminders.apply(refresh)?null:"saveFailed";}
    private void saveOnly(){error=LiveReminders.settings().save()?null:"saveFailed";}
    @Override public void onClose(){
        if(sources){
            sources=false;error=null;address=LiveReminders.settings().source;
            number=Long.toString(LiveReminders.settings().room);rebuildWidgets();
        }else{saveOnly();minecraft.setScreen(parent);}
    }
    @Override public void removed(){saveOnly();}
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        super.render(g,mx,my,partial);
        g.drawCenteredString(font,title,width/2,top-19,0xffb7f5ce);
        if(sources){
            g.drawString(font,tr("url"),left,top+2,0xffffff);
            g.drawString(font,tr("room"),left,top+42,0xffffff);
            g.drawCenteredString(font,tr("hint"),width/2,top+81,0xffc5dae6);
            var s=LiveReminders.settings();
            g.drawCenteredString(font,tr("status",tr(s.enabled?LiveReminders.wikiStatus:"off"),tr(s.enabled&&s.checkRoom?LiveReminders.roomStatus:"off")),width/2,top+124,0xffacf1d2);
        }
        g.drawCenteredString(font,tr(error!=null?error:sources?"applyHint":"privacy"),width/2,top+(sources?145:169),error==null?0xffc2c2c2:0xffff8989);
    }
}
