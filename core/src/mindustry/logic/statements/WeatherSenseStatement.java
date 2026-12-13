package mindustry.logic.statements;

import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import mindustry.*;
import mindustry.annotations.Annotations.*;
import mindustry.gen.*;
import mindustry.logic.*;
import mindustry.logic.instructions.*;
import mindustry.type.*;
import mindustry.ui.*;

@RegisterStatement("weathersense")
public class WeatherSenseStatement extends LogicStatement{
    public String to = "result";
    public String weather = "@rain";

    @Override
    public void build(Table table){
        field(table, to, str -> to = str);

        table.add(" = ");
        table.add(bundle("weather"));

        weatherField(table, weather, str -> weather = str);
    }

    @Override
    public boolean privileged(){
        return true;
    }

    @Override
    public LogicInstruction build(LogicAssembler builder){
        return new SenseWeatherI(builder.var(weather), builder.var(to));
    }

    @Override
    public LogicCategory category(){
        return LogicCategory.world;
    }
}
