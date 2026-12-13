package mindustry.logic.statements;

import arc.*;
import arc.func.*;
import arc.scene.style.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import mindustry.*;
import mindustry.annotations.Annotations.*;
import mindustry.content.*;
import mindustry.gen.*;
import mindustry.logic.*;
import mindustry.logic.instructions.*;
import mindustry.type.*;
import mindustry.ui.*;

import static mindustry.Vars.*;
import static mindustry.logic.LogicCanvas.*;

@RegisterStatement("setprop")
public class SetPropStatement extends LogicStatement{
    public String type = "@copper", of = "block1", value = "0";

    private transient int selected = 0;
    private transient TextField tfield;

    @Override
    public void build(Table table){
        table.add(bundle("set")).padLeft(6f);

        tfield = field(table, type, str -> type = str).padRight(0f).get();

        table.button(b -> {
            b.image(Icon.pencilSmall);
            //240
            b.clicked(() -> showSelectTable(b, (t, hide) -> {
                Cons<UnlockableContent> pick = content -> {
                    stype("@" + content.name);
                    hide.run();
                };

                Table[] tables = {
                //items
                new Table(i -> contentIcons(i.left(), Vars.content.items(), item -> !item.hidden, pick)),
                //liquids
                new Table(i -> contentIcons(i.left(), Vars.content.liquids(), liquid -> liquid.unlockedNow() && !liquid.hidden, pick)),
                //status effects
                new Table(i -> {
                    i.left();
                    for(StatusEffect status : Vars.content.statusEffects()){
                        if(!status.unlockedNow() || !status.show || status == StatusEffects.none) continue;
                        i.button(status.localizedName, status.uiIcon != Core.atlas.find("error") ? new TextureRegionDrawable(status.uiIcon) : Icon.effect, Styles.flatt, iconSmall, () -> {
                            stype("@status-" + status.name);
                            hide.run();
                        }).size(240f, 40f).marginLeft(5f).row();
                    }
                }),
                //sensors
                new Table(i -> {
                    for(LogicProp property : LogicProp.settable){
                        i.button(bundle(property), Styles.flatt, () -> {
                            stype("@" + property.name());
                            hide.run();
                        }).size(240f, 40f).self(c -> tooltip(c, property)).row();
                    }
                })
                };

                tabs(t, tables, new Drawable[]{Icon.box, Icon.liquid, Icon.effect, Icon.tree}, selected, i -> selected = i);
            }));
        }, Styles.logict, () -> {
        }).size(40f).padLeft(-1).color(table.color);

        table.add(bundle("of")).self(this::param);

        field(table, of, str -> of = str).width(isCompact() ? 170f : 180f);

        table.add(bundle("to"));

        field(table, value, str -> value = str).width(isCompact() ? 170f : 180f);
    }

    private void stype(String text){
        tfield.setText(text);
        this.type = text;
    }

    @Override
    public boolean privileged(){
        return true;
    }

    @Override
    public LogicInstruction build(LogicAssembler builder){
        return new SetPropI(builder.var(type), builder.var(of), builder.var(value));
    }

    @Override
    public LogicCategory category(){
        return LogicCategory.world;
    }
}
