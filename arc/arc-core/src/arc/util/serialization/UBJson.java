package arc.util.serialization;

import arc.files.*;
import arc.struct.*;
import arc.util.*;
import arc.util.io.*;
import arc.util.serialization.Jval.*;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Reads UBJSON from a stream into a {@link Jval} tree. */
public class UBJson{

    /** Writes the value to the file, compressed with zlib or not. */
    public static void write(Jval value, Fi file, boolean compressed){
        try(OutputStream out = compressed ? new FastDeflaterOutputStream(file.write(false, 8192)) : file.write(false, 8192)){
            write(value, out);
        }catch(IOException e){
            throw new ArcRuntimeException("Error writing file: " + file, e);
        }
    }

    public static void write(Jval value, OutputStream output) throws IOException{
        DataOutputStream out = output instanceof DataOutputStream ? (DataOutputStream)output : new DataOutputStream(output);
        writeValue(value, out);
        out.flush();
    }

    private static void writeValue(Jval value, DataOutputStream out) throws IOException{
        switch(value.type()){
            case object:
                writeObject(value, out);
                break;
            case array:
                writeArray(value, out);
                break;
            case string:
                writeString(value.asString(), out);
                break;
            case number:
                if(value.isLong()) writeLong(value.asLong(), out);
                else writeDouble(value.asDouble(), out);
                break;
            case bool:
                out.writeByte(value.isTrue() ? 'T' : 'F');
                break;
            default:
                out.writeByte('Z');
                break;
        }
    }

    private static void writeObject(Jval value, DataOutputStream out) throws IOException{
        out.writeByte('{');
        for(ObjectMap.Entry<String, Jval> entry : value.asObject()){
            writeSize(entry.key.getBytes(Strings.utf8).length, out);
            out.write(entry.key.getBytes(Strings.utf8));
            writeValue(entry.value, out);
        }
        out.writeByte('}');
    }

    private static void writeArray(Jval value, DataOutputStream out) throws IOException{
        out.writeByte('[');
        Jval.JsonArray arr = value.asArray();
        for(int i = 0; i < arr.size; i++) writeValue(arr.get(i), out);
        out.writeByte(']');
    }

    private static void writeString(String value, DataOutputStream out) throws IOException{
        byte[] bytes = value.getBytes(Strings.utf8);
        out.writeByte('S');
        writeSize(bytes.length, out);
        out.write(bytes);
    }

    private static void writeSize(int size, DataOutputStream out) throws IOException{
        if(size <= Byte.MAX_VALUE){
            out.writeByte('i');
            out.writeByte(size);
        }else if(size <= Short.MAX_VALUE){
            out.writeByte('I');
            out.writeShort(size);
        }else{
            out.writeByte('l');
            out.writeInt(size);
        }
    }

    private static void writeLong(long value, DataOutputStream out) throws IOException{
        if(value >= Byte.MIN_VALUE && value <= Byte.MAX_VALUE){
            out.writeByte('i');
            out.writeByte((int)value);
        }else if(value >= Short.MIN_VALUE && value <= Short.MAX_VALUE){
            out.writeByte('I');
            out.writeShort((int)value);
        }else if(value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE){
            out.writeByte('l');
            out.writeInt((int)value);
        }else{
            out.writeByte('L');
            out.writeLong(value);
        }
    }

    private static void writeDouble(double value, DataOutputStream out) throws IOException{
        if(value == (long)value){
            writeLong((long)value, out);
        }else if(value == (float)value){
            out.writeByte('d');
            out.writeFloat((float)value);
        }else{
            out.writeByte('D');
            out.writeDouble(value);
        }
    }

    /** Reads the file, compressed with zlib or not. */
    public static Jval read(Fi file){
        try(InputStream in = isCompressed(file) ? new InflaterInputStream(file.read(8192)) : file.read(8192)){
            return read(in);
        }catch(IOException e){
            throw new ArcRuntimeException("Error parsing file: " + file, e);
        }
    }

    /** @return whether the file starts with a zlib header. UBJSON never starts with 'x' (0x78). */
    private static boolean isCompressed(Fi file){
        byte[] header = new byte[2];
        return file.readBytes(header, 0, 2) == 2 && header[0] == 0x78
            && (header[1] == 0x01 || header[1] == 0x5E || header[1] == (byte)0x9C || header[1] == (byte)0xDA);
    }

    public static Jval read(InputStream input) throws IOException{
        DataInputStream in = input instanceof DataInputStream ? (DataInputStream)input : new DataInputStream(input);
        return readValue(in, in.readByte());
    }

    private static Jval readValue(DataInputStream in, byte type) throws IOException{
        switch(type){
            case '[':
                return readArray(in);
            case '{':
                return readObject(in);
            case 'Z':
                return Jval.NULL;
            case 'T':
                return Jval.TRUE;
            case 'F':
                return Jval.FALSE;
            case 'B':
            case 'U':
                return Jval.valueOf(readUChar(in));
            case 'i':
                return Jval.valueOf(in.readByte());
            case 'I':
                return Jval.valueOf(in.readShort());
            case 'l':
                return Jval.valueOf(in.readInt());
            case 'L':
                return Jval.valueOf(in.readLong());
            case 'd':
                return Jval.valueOf(in.readFloat());
            case 'D':
                return Jval.valueOf(in.readDouble());
            case 's':
            case 'S':
                return Jval.valueOf(readString(in, type));
            case 'C':
                return Jval.valueOf(String.valueOf(in.readChar()));
            default:
                throw new ArcRuntimeException("Unrecognized data type: " + (char)type);
        }
    }

    private static Jval readArray(DataInputStream in) throws IOException{
        Jval result = Jval.newArray();
        byte type = in.readByte();
        while(type != ']'){
            result.add(readValue(in, type));
            type = in.readByte();
        }
        return result;
    }

    private static Jval readObject(DataInputStream in) throws IOException{
        JsonMap result = Jval.newObject();
        byte type = in.readByte();
        while(type != '}'){
            String key = readBytes(in, readSize(in, type));
            result.putAdd(key, readValue(in, in.readByte()));
            type = in.readByte();
        }
        return result;
    }

    private static String readString(DataInputStream in, byte type) throws IOException{
        long size = type == 's' ? readUChar(in) : readSize(in, in.readByte());
        return readBytes(in, size);
    }

    private static String readBytes(DataInputStream in, long size) throws IOException{
        if(size < 0 || size > Integer.MAX_VALUE - 8) throw new IOException("Invalid string length: " + size);
        int length = (int)size;
        byte[] data = new byte[Math.min(length, 1 << 16)];
        int read = 0;
        while(read < length){
            if(read == data.length) data = Arrays.copyOf(data, (int)Math.min(length, data.length * 2L));
            int n = in.read(data, read, data.length - read);
            if(n < 0) throw new EOFException("Unexpected end of data, " + (length - read) + " bytes of string remaining.");
            read += n;
        }
        return new String(data, 0, length, Strings.utf8);
    }

    private static long readSize(DataInputStream in, byte type) throws IOException{
        switch(type){
            case 'i':
                return readUChar(in);
            case 'I':
                return readUShort(in);
            case 'l':
                return in.readInt() & 0xFFFFFFFFL;
            case 'L':
                return in.readLong();
            default:
                throw new ArcRuntimeException("Unrecognized size type: " + (char)type);
        }
    }

    private static int readUChar(DataInputStream in) throws IOException{
        return in.readByte() & 0xFF;
    }

    private static int readUShort(DataInputStream in) throws IOException{
        return in.readShort() & 0xFFFF;
    }
}