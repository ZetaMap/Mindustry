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

@RegisterStatement("weatherset")
public class WeatherSetStatement extends LogicStatement{
    public String weather = "@rain", state = "true";

    @Override
    public void build(Table table){
        weatherField(table, weather, str -> weather = str);

        fields(table, "state", state, str -> state = str);
    }

    @Override
    public boolean privileged(){
        return true;
    }

    @Override
    public LogicInstruction build(LogicAssembler builder){
        return new SetWeatherI(builder.var(weather), builder.var(state));
    }

    @Override
    public LogicCategory category(){
        return LogicCategory.world;
    }
}
