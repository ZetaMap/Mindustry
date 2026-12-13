package mindustry.logic.statements;

import arc.func.*;
import arc.scene.style.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import mindustry.*;
import mindustry.annotations.Annotations.*;
import mindustry.gen.*;
import mindustry.logic.*;
import mindustry.logic.instructions.*;
import mindustry.type.*;
import mindustry.ui.*;
import mindustry.world.*;

import static mindustry.Vars.*;
import static mindustry.logic.LogicCanvas.*;

@RegisterStatement("sensor")
public class SensorStatement extends LogicStatement{
    public String to = "result";
    public String from = "block1", type = "@copper";

    private transient int selected = 0;
    private transient TextField tfield;

    @Override
    public void build(Table table){
        field(table, to, str -> to = str);

        table.add(" = ");

        tfield = field(table, type, str -> type = str).width(LogicCanvas.isCompact() ? 140f : 180f).padRight(0f).get();

        table.button(b -> {
            b.image(Icon.pencilSmall);
            //240
            b.clicked(() -> showSelectTable(b, (t, hide) -> {
                Boolf<UnlockableContent> shown = content -> content.unlockedNow() && !content.isHidden();
                Cons<UnlockableContent> pick = content -> {
                    stype("@" + content.name);
                    hide.run();
                };

                Table[] tables = {
                //items
                new Table(i -> contentIcons(i.left(), Vars.content.items(), shown, pick)),
                //liquids
                new Table(i -> contentIcons(i.left(), Vars.content.liquids(), shown, pick)),
                new Table(i -> {
                    contentIcons(i.left(), Vars.content.units(), shown, pick);
                    contentIcons(i, Vars.content.blocks(), shown, pick);
                }),
                //sensors
                new Table(i -> {
                    boolean currentPrivileged = ui.logic.isShown() && ui.logic.isPrivileged();
                    for(LogicProp sensor : (currentPrivileged ? LogicProp.senseablePrivileged : LogicProp.senseable)){
                        i.button(bundle(sensor), Styles.flatt, () -> {
                            stype("@" + sensor.name());
                            hide.run();
                        }).size(240f, 40f).self(c -> tooltip(c, sensor)).row();
                    }
                })
                };

                tabs(t, tables, new Drawable[]{Icon.box, Icon.liquid, Icon.units, Icon.tree}, selected, i -> selected = i);
            }));
        }, Styles.logict, () -> {
        }).size(40f).padLeft(-1).color(table.color);

        table.add(bundle("in")).padLeft(6f).padRight(6f).self(this::param);

        field(table, from, str -> from = str);
    }

    private void stype(String text){
        tfield.setText(text);
        this.type = text;
    }

    @Override
    public LogicInstruction build(LogicAssembler builder){
        return new SenseI(builder.var(from), builder.var(to), builder.var(type));
    }

    @Override
    public LogicCategory category(){
        return LogicCategory.block;
    }
}
