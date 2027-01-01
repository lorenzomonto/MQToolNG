/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package UI.Helpers;

import UI.Models.MQOuput.MQOutputTopicModel;
import UI.Models.MQOuput.MQOutputProcessModel;
import UI.Models.MQOuput.MQOutputQueueModel;
import UI.Models.MQOuput.MQOutputListenerModel;
import UI.Models.MQOuput.MQOutputSubModel;
import UI.Models.MQOuput.MQOutputChannelModel;
import UI.Models.MQOuput.MQOuputServiceModel;
import UI.Models.MQOuput.MQOuputModel;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.JProgressBar;

/**
 *
 * @author jzhou
 */
public class MQCommandParser {
    
    private static final Pattern DEFINE = Pattern.compile("(?:DEFINE|DEF)\\s+([A-Z]+)\\s*(?=\\()", Pattern.CASE_INSENSITIVE);
    // An attribute that dmpmqcfg and SaveQmgr write as a comment, e.g. "*  ALTDATE(2026-11-12) +"
    private static final Pattern COMMENTED_ATTRIBUTE = Pattern.compile("\\*\\s*([A-Z]+\\(.*\\))\\s*[+-]?");
    private static final Pattern QUEUE_MANAGER = Pattern.compile("\\*\\s*(?:QMNAME\\s*\\(([^)]*)\\).*|Queue manager name:(.*)|Definitions of queue manager (.*))", Pattern.CASE_INSENSITIVE);

    /** Writes the definitions of all the files in the CSV file; nothing is written when a file cannot be read or has none. */
    public static void ProcessFiles(File[] inputPaths, String outputPath, JProgressBar progressBar) throws IOException{
        ArrayList<MQOuputModel> models = new ArrayList<>();
        for(int i = 0; i < inputPaths.length; i++){
            MQOuputModel model = Parse(Files.readAllBytes(inputPaths[i].toPath()));
            if(isEmpty(model)){
                throw new IOException("No object definitions (DEFINE commands) found in " + inputPaths[i].getPath());
            }
            models.add(model);
            if(progressBar != null){
                progressBar.setValue(((i + 1) * 100) / inputPaths.length);
            }
        }
        for(MQOuputModel model : models){
            writeFile(outputPath, model);
        }
    }

    private static boolean isEmpty(MQOuputModel model){
        return model.queueModelList.isEmpty() && model.channelModelList.isEmpty() && model.processModelList.isEmpty() && model.ListenerModelList.isEmpty()
                && model.ServiceModelList.isEmpty() && model.TopicModelList.isEmpty() && model.SubModelList.isEmpty();
    }

    private static MQOuputModel Parse(byte[] content){
        String text = new String(content, StandardCharsets.UTF_8);
        if(text.indexOf('\uFFFD') >= 0){
            // Not UTF-8: a file written on Windows
            text = new String(content, Charset.forName("windows-1252"));
        }
        return Parse(text.startsWith("\uFEFF") ? text.substring(1) : text);
    }

    /** The objects defined by the MQSC commands of SaveQmgr, dmpmqcfg or this program. */
    static MQOuputModel Parse(String text){
        MQOuputModel model = new MQOuputModel();
        String queueManager = null;
        StringBuilder command = new StringBuilder();
        // True when the last line goes on with the next one
        boolean open = false;
        // True when it goes on from its first column ("-"), not from the first character ("+")
        boolean keepSpaces = false;
        for(String line : text.split("\\r?\\n")){
            String trimmed = line.trim();
            if(trimmed.startsWith("*")){
                Matcher name = QUEUE_MANAGER.matcher(trimmed);
                if(name.matches() && queueManager == null){
                    String value = name.group(1) != null ? name.group(1) : name.group(2) != null ? name.group(2) : name.group(3);
                    queueManager = unquote(value.trim());
                }
                Matcher attribute = COMMENTED_ATTRIBUTE.matcher(trimmed);
                if(open && !keepSpaces && attribute.matches()){
                    command.append(attribute.group(1)).append(' ');
                }
                continue;
            }
            if(open && trimmed.isEmpty()){
                open = false;
            }
            else{
                String part = keepSpaces ? line.stripTrailing() : trimmed;
                open = part.endsWith("+") || part.endsWith("-");
                keepSpaces = part.endsWith("-");
                command.append(open ? part.substring(0, part.length() - 1) : part);
            }
            if(!open){
                addObject(model, queueManager, command.toString().trim());
                command.setLength(0);
                keepSpaces = false;
            }
        }
        addObject(model, queueManager, command.toString().trim());
        return model;
    }

    private static void addObject(MQOuputModel model, String queueManager, String command){
        Matcher define = DEFINE.matcher(command);
        if(!define.lookingAt()){
            return;
        }
        Object object;
        switch(define.group(1).toUpperCase(Locale.ROOT)){
            case "QLOCAL": case "QL":
                object = queue(model, "LOCAL");
                break;
            case "QREMOTE": case "QR":
                object = queue(model, "REMOTE");
                break;
            case "QALIAS": case "QA":
                object = queue(model, "ALIAS");
                break;
            case "QMODEL": case "QM":
                object = queue(model, "MODEL");
                break;
            case "CHANNEL": case "CHL":
                object = add(model.channelModelList, new MQOutputChannelModel());
                break;
            case "PROCESS": case "PRO":
                object = add(model.processModelList, new MQOutputProcessModel());
                break;
            case "LISTENER": case "LSTR":
                object = add(model.ListenerModelList, new MQOutputListenerModel());
                break;
            case "SERVICE":
                object = add(model.ServiceModelList, new MQOuputServiceModel());
                break;
            case "TOPIC":
                object = add(model.TopicModelList, new MQOutputTopicModel());
                break;
            case "SUB":
                object = add(model.SubModelList, new MQOutputSubModel());
                break;
            default:
                return;
        }
        setValue(object, "QMGR", queueManager);
        int end = valueEnd(command, define.end());
        setValue(object, "NAME", unquote(command.substring(define.end() + 1, end)));
        assignValues(object, command, end + 1);
    }

    private static <T> T add(ArrayList<T> list, T object){
        list.add(object);
        return object;
    }

    private static MQOutputQueueModel queue(MQOuputModel model, String type){
        MQOutputQueueModel queue = add(model.queueModelList, new MQOutputQueueModel());
        queue.TYPE = type;
        return queue;
    }

    // The attributes after the name: KEY(value) or a flag such as NOTRIGGER
    private static void assignValues(Object object, String command, int i){
        while(i < command.length()){
            if(!Character.isLetterOrDigit(command.charAt(i))){
                i++;
                continue;
            }
            int start = i;
            while(i < command.length() && Character.isLetterOrDigit(command.charAt(i))){
                i++;
            }
            String name = command.substring(start, i).toUpperCase(Locale.ROOT);
            int next = i;
            while(next < command.length() && command.charAt(next) == ' '){
                next++;
            }
            if(next < command.length() && command.charAt(next) == '('){
                int end = valueEnd(command, next);
                setValue(object, name.equals("CHLTYPE") ? "TYPE" : name, unquote(command.substring(next + 1, end)));
                i = end + 1;
            }
            else{
                setValue(object, name.equals("NOHARDENBO") || name.equals("NOSHARE") || name.equals("NOTRIGGER") ? name.substring(2) : name, name);
            }
        }
    }

    // Position of the parenthesis that closes the one at open: those in quoted text do not count
    private static int valueEnd(String command, int open){
        int depth = 0;
        boolean quoted = false;
        for(int i = open; i < command.length(); i++){
            char c = command.charAt(i);
            if(c == '\''){
                quoted = !quoted;
            }
            else if(!quoted && c == '('){
                depth++;
            }
            else if(!quoted && c == ')' && --depth == 0){
                return i;
            }
        }
        return command.length();
    }

    // The value without the quotes around it or around each of its names; '' is a quote of the text
    private static String unquote(String value){
        StringBuilder text = new StringBuilder();
        boolean quoted = false;
        for(int i = 0; i < value.length(); i++){
            char c = value.charAt(i);
            if(c != '\''){
                text.append(c);
            }
            else if(quoted && i + 1 < value.length() && value.charAt(i + 1) == '\''){
                text.append(c);
                i++;
            }
            else{
                quoted = !quoted;
            }
        }
        return text.toString().trim();
    }

    // The attributes without a column are left out
    private static void setValue(Object object, String name, String value){
        try{
            object.getClass().getField(name).set(object, value);
        }
        catch(NoSuchFieldException ex){
            // No column
        }
        catch(IllegalAccessException ex){
            throw new IllegalStateException(ex);
        }
    }
    
    private static void writeFile(String path, MQOuputModel model) throws IOException{
        writeModelToCSV((ArrayList<Object>)(Object)model.queueModelList, path);
        writeModelToCSV((ArrayList<Object>)(Object)model.channelModelList, path);
        writeModelToCSV((ArrayList<Object>)(Object)model.TopicModelList, path);
        writeModelToCSV((ArrayList<Object>)(Object)model.SubModelList, path);
        writeModelToCSV((ArrayList<Object>)(Object)model.processModelList, path);
        writeModelToCSV((ArrayList<Object>)(Object)model.ServiceModelList, path);
        writeModelToCSV((ArrayList<Object>)(Object)model.ListenerModelList, path);
    }
    
    private static void writeModelToCSV(ArrayList<Object> models, String filePath) throws IOException{
        if(models != null && models.size() > 0){
            filePath = checkFilePath(filePath, "csv");
            try(BufferedWriter out = new BufferedWriter(new FileWriter(new File(filePath),true))){
                Field[] fields = models.get(0).getClass().getFields();
                ArrayList<String> row = new ArrayList<>();
                for(Field field : fields){
                    row.add(field.getName());
                }
                out.write(String.join(",", row) + "\r\n");
                for(Object model : models){
                    row.clear();
                    for(Field field : fields){
                        try {
                            row.add(csvValue((String)field.get(model)));
                        } catch (IllegalAccessException ex) {
                            throw new IllegalStateException(ex);
                        }
                    }
                    out.write(String.join(",", row) + "\r\n");
                }
            }
        }
    }

    private static String csvValue(String value){
        if(value == null){
            return " ";
        }
        return value.indexOf(',') >= 0 || value.indexOf('"') >= 0 ? "\"" + value.replace("\"", "\"\"") + "\"" : value;
    }
    
    private static String checkFilePath(String filePath, String extension){
        int lastIndexOf = filePath.lastIndexOf(".");
        if (lastIndexOf == -1 || !extension.equals(filePath.substring(lastIndexOf + 1).toLowerCase())) {
            return filePath + "." + extension;
        }
        return filePath;      
    }
}
