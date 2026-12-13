package mindustry.graphics.g3d;

import arc.math.*;
import arc.util.*;

public class MultiMesh implements GenericMesh{
    GenericMesh[] meshes;

    public MultiMesh(GenericMesh... meshes){
        this.meshes = meshes;
    }

    @Override
    public void render(PlanetParams params, Mat3D projection, Mat3D transform){
        Structs.each(v -> v.render(params, projection, transform), meshes);
    }

    @Override
    public void dispose(){
        Structs.each(mesh -> mesh.dispose(), meshes);
    }
}
