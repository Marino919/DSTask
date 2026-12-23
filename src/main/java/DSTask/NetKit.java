package DSTask;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;

public class NetKit {
    private final ByteBufferPair bufferPair;
    private final SocketChannel serverChannel;
    private final Selector selector;

    public ByteBufferPair getBufferPair() {
        return bufferPair;
    }
    public SocketChannel getServerChannel() {
        return serverChannel;
    }
    public NetKit(SocketChannel serverChannel, Selector selector) {
        this.bufferPair = new ByteBufferPair();
        this.serverChannel = serverChannel;
        this.selector = selector;
    }

    public void sendCommand(String command) throws IOException {
        if (command == null) return;
        if (!command.contains("\n")) {
            command = command + "\n";
        }
        ByteBuffer outBuf = bufferPair.getOutgoingBuffer();
        outBuf.clear();
        outBuf.put(command.getBytes(StandardCharsets.UTF_8));
        outBuf.flip();
        int zeroCount = 0;

        while (outBuf.hasRemaining() && zeroCount < 3) {
            int bytesWritten = serverChannel.write(outBuf);
            if (bytesWritten == 0) {
                zeroCount++;
            }
        }
        outBuf.clear();
    }

    public String loadResponse() throws IOException{
        ByteBuffer inBuf = bufferPair.getIncomingBuffer();
        String loadedString = null;
        int zeroCount = 0;

        while (zeroCount < 3) {
            int bytesRead = serverChannel.read(inBuf);
            if (bytesRead == -1) {
                throw new IOException("Server Disconnected!");
            }
            if (bytesRead == 0) {
                zeroCount++;
            }
        }

        byte[] buf = inBuf.array();
        int endPos = -1;

        for (int i = 0; i < inBuf.position(); i++) {
            if (buf[i] == '\n') {
                endPos = i+1;
                break;
            }
        }

        if (endPos == -1 && inBuf.position() == inBuf.capacity()) {
            throw new Error("Server sending no newline");
        }

        loadedString =  new String(buf, 0, endPos);

        inBuf.flip();
        inBuf.position(endPos);
        inBuf.compact();

        return loadedString;

    }

    public String sendAndAwait(String string) {

        try {
            sendCommand(string);

            while (true) {
                selector.select();
                Set<SelectionKey> keys = selector.selectedKeys();
                SelectionKey key = keys.iterator().next();
                if (!keys.isEmpty() && key.isReadable()) {
                    String response;
                    response = loadResponse();
                    return response;
                }
            }
        } catch (IOException e) {
            return null;
        }

    }

    public boolean logIn(String command) throws InvalidRequestException {
        if (!(command.contains("LOGIN") || command.contains("REGISTER"))) throw new InvalidRequestException();

        String response = sendAndAwait(command);
        if (response == null) throw new Error("Server unresponsive");
        if (response.contains("Login successfully")) {
            System.out.print("response -> " + response);
            String openResponse = sendAndAwait("OPEN DSTask_names\n");
            if (openResponse == null) throw new Error("Server unresponsive");
            openResponse = sendAndAwait("CLOSE\n");
            if (openResponse == null) throw new Error("Server unresponsive");
            openResponse = sendAndAwait("OPEN DSTask_data\n");
            if (openResponse == null) throw new Error("Server unresponsive");
            return true;
        } else {
            return false;
        }
    }

    public String eventNameSearch(String name) throws Error{
        String response = sendAndAwait("CLOSE\n");
        if (!response.contains("OK")) throw new Error("1# closing failed: getting event name");

        response = sendAndAwait("OPEN DSTask_names\n");
        if (!response.contains("OK")) throw new Error("1# opening failed: getting event name");

        response = sendAndAwait("GET " + name.strip() + "\n");

        String reopen = sendAndAwait("CLOSE\n");
        if (!reopen.contains("OK")) throw new Error("2# closing failed: getting event name");
        reopen = sendAndAwait("OPEN DSTask_data\n");
        if (!reopen.contains("OK")) throw new Error("2# opening failed: getting event name");

        return response.contains("VALUE")?response:null;

    }

    private boolean addEventName(String name, String[] dates) throws Error{

        String response = sendAndAwait("CLOSE\n");
        if (!response.contains("OK")) throw new Error("1# closing failed: adding event name");

        response = sendAndAwait("OPEN DSTask_names\n");
        if (!response.contains("OK")) throw new Error("1# Opening failed: adding event name");

        StringBuilder putBuilder = new StringBuilder();
        putBuilder.append("PUT ")
                .append(name.strip())
                .append(" ")
                .append(dates[0])
                .append(";");
        if (dates.length > 1) {
            putBuilder.append(dates[1]);
        } else {
            putBuilder.append("x");
        }
        putBuilder.append("\n");
        response = sendAndAwait(putBuilder.toString());

        String reopen = sendAndAwait("CLOSE\n");
        if (!reopen.contains("OK")) throw new Error("2# closing failed: adding event name");
        reopen = sendAndAwait("OPEN DSTask_data\n");
        if (!reopen.contains("OK")) throw new Error("2# opening failed: adding event name");

        return response.contains("OK");
    }

    private boolean deleteEventName(String name) {
        String response = sendAndAwait("CLOSE\n");
        if (!response.contains("OK")) throw new Error("1# closing failed: adding event name");

        response = sendAndAwait("OPEN DSTask_names\n");
        if (!response.contains("OK")) throw new Error("1# Opening failed: adding event name");

        response = sendAndAwait("DELETE " + name.strip()  + "\n");

        String reopen = sendAndAwait("CLOSE\n");
        if (!reopen.contains("OK")) throw new Error("2# closing failed: adding event name");
        reopen = sendAndAwait("OPEN DSTask_data\n");
        if (!reopen.contains("OK")) throw new Error("2# opening failed: adding event name");

        return response.contains("OK");
    }

    private boolean createPhase(String request) throws InvalidRequestException{
        String[] words = request.split(" ");
        if (words.length < 5) return false;
        String name = words[2];
        if (eventNameSearch(name)!=null || request.contains("/.:;,\"'")) throw new InvalidRequestException();

        String beginDateString = words[3];
        String endDateString = words[4];
        String tag1 = "BEGIN";
        String tag2 = "END";
        LocalDate beginDate;
        LocalDate endDate;
        try {
            beginDate = LocalDate.parse(beginDateString);
            endDate = LocalDate.parse(endDateString);
        } catch (DateTimeParseException e) {
            throw new InvalidRequestException("Dates incorrectly specified");
        }
        long days = ChronoUnit.DAYS.between(beginDate, endDate);
        if ( days > 365 ) throw new InvalidRequestException();
        days = ChronoUnit.DAYS.between(LocalDate.now(), endDate);
        if (days > 365*3) throw new InvalidRequestException("You are planning too far ahead!");

        for (LocalDate date = beginDate;
             date.isBefore(endDate) || date.isEqual(endDate);
             date = date.plusDays(1)) {

            String getDateResponse = sendAndAwait("GET " + date + "\n");
            if (getDateResponse == null) throw new Error("Server unresponsive");

            StringBuilder putBuilder = new StringBuilder();
            putBuilder.append("PUT ")
                    .append(date)
                    .append(" ");

            if (getDateResponse.startsWith("VALUE: ")) { //day exists (other values present)
                String dateValue = getDateResponse.substring("VALUE: ".length()).replace("\n", "");
                putBuilder.append(dateValue);
            }

            if (date.equals(beginDate)) {
                putBuilder.append(tag1)
                        .append(":");
            } else if (date.equals(endDate)) {
                putBuilder.append(tag2)
                        .append(":");
            } else {
                putBuilder.append("ONGOING")
                        .append(":");
            }

            putBuilder.append(name)
                    .append(";\n");

            String response = sendAndAwait(putBuilder.toString());
            if (response == null) throw new Error("Server unresponsive");
            if (!response.contains("OK")) throw new Error("Unable to write to database");
        }

        String[] dates = {beginDateString, endDateString};
        return addEventName(name, dates);
    }

    private boolean createEvent(String request) throws InvalidRequestException {
        String[] words = request.split(" ");
        if (words.length < 4) return false;
        String name = words[2];
        if (eventNameSearch(name)!=null || request.contains("/.:;,\"'")) throw new InvalidRequestException();
        String dateString = words[3];
        String tag = "TODAY";
        LocalDate date;
        try {
            date = LocalDate.parse(dateString);
        } catch (DateTimeParseException e) {
            throw new InvalidRequestException("Date incorrectly specified");
        }

        long days = ChronoUnit.DAYS.between(LocalDate.now(), date);
        if (days > 365*3) throw new InvalidRequestException("You are planning too far ahead!");

        String getDateResponse = sendAndAwait("GET " + date + "\n");
        if (getDateResponse == null) throw new Error("Server unresponsive");

        StringBuilder putBuilder = new StringBuilder();
        putBuilder.append("PUT ")
                .append(date)
                .append(" ");

        if (getDateResponse.startsWith("VALUE: ")) { //day exists (other values present)
            String dateValue = getDateResponse.substring("VALUE: ".length()).replace("\n", "");
            putBuilder.append(dateValue);
        }

        putBuilder.append(tag)
                .append(":")
                .append(name)
                .append(";\n");

        String response = sendAndAwait(putBuilder.toString());
        if (response == null) throw new Error("Server unresponsive");
        String[] dates = {dateString};
        return response.contains("OK") && addEventName(name, dates);
    }

    public static String deleteFromValues(String values, String name) {
        LinkedList<String> ongoings = new LinkedList<String>(List.of(values.split(";")));
        int len = ongoings.size();
        for (int i = 0; i < len; i++) {
            String entry = ongoings.get(i);
            String[] split = entry.split(":");
            String entryName = split[1];
            if (entryName.equals(name)) {
                ongoings.remove(i);
                i--;
                len--;
            }
        }
        //turn ongoings into value, so that it can be put in
        StringBuilder putValue = new StringBuilder();
        for (String o: ongoings) {
            putValue.append(o)
                    .append(";");
        }
        return putValue.toString();
    }

    private boolean deletePhase(String request) throws InvalidRequestException {
        String[] words = request.split(" ");
        if (words.length < 5) return false;
        String name = words[2];
        if (eventNameSearch(name)==null || request.contains("/.:;,\"'")) throw new InvalidRequestException();

        String beginDateString = words[3];
        String endDateString = words[4];
        LocalDate beginDate;
        LocalDate endDate;
        try {
            beginDate = LocalDate.parse(beginDateString);
            endDate = LocalDate.parse(endDateString);
        } catch (DateTimeParseException e) {
            throw new InvalidRequestException("Dates incorrectly specified");
        }

        long days = ChronoUnit.DAYS.between(beginDate, endDate);
        if ( days > 365 ) return false;

        for (LocalDate date = beginDate;
             date.isBefore(endDate) || date.isEqual(endDate);
             date = date.plusDays(1)) {

            String getDateResponse = sendAndAwait("GET " + date + "\n");
            if (getDateResponse == null) throw new Error("Server unresponsive");
            if (!getDateResponse.startsWith("VALUE: ")) continue;

            String dateValue = getDateResponse.substring("VALUE: ".length()).replace("\n", "");

            String putValue = deleteFromValues(dateValue, name);

            if (putValue.isBlank()) {
                String response = sendAndAwait("DELETE " + date + "\n");
                if (response == null) throw new Error("Server unresponsive");
            } else {
                StringBuilder putBuilder = new StringBuilder()
                        .append("PUT ")
                        .append(date)
                        .append(" ")
                        .append(putValue)
                        .append("\n");
                String response = sendAndAwait(putBuilder.toString());
                if (response == null) throw new Error("Server unresponsive");
                if (response.contains("ERR")) throw new Error("Failed to put into file, but server responsive");
            }
        }
        return deleteEventName(name);
    }

    private boolean deleteEvent(String request) throws InvalidRequestException {
        String[] words = request.split(" ");
        if (words.length < 4) return false;
        String name = words[2];
        if (eventNameSearch(name)==null || request.contains("/.:;,\"'")) throw new InvalidRequestException();

        String dateString = words[3];
        LocalDate date;
        try {
            date = LocalDate.parse(dateString);
        } catch (DateTimeParseException e) {
            throw new InvalidRequestException("Date incorrectly specified");
        }

        String getDateResponse= sendAndAwait("GET " + date + "\n");
        if (getDateResponse == null) throw new Error("Server unresponsive");
        if(!getDateResponse.startsWith("VALUE: ")) { //key not present or another error
            if (getDateResponse.startsWith("ERR") &&  getDateResponse.contains("key")) throw new InvalidRequestException("That key does not exist");
            else throw new Error("Server acting weirdly");
        }

        String dateValue = getDateResponse.substring("VALUE: ".length()).replace("\n", "");

        String putValue = deleteFromValues(dateValue, name);

        String response;
        if (putValue.isBlank()) {
            response = sendAndAwait("DELETE " + date + "\n");
            if (response == null) throw new Error("Server unresponsive");
        } else {
            StringBuilder putBuilder = new StringBuilder()
                    .append("PUT ")
                    .append(date)
                    .append(" ")
                    .append(putValue)
                    .append("\n");
            response = sendAndAwait(putBuilder.toString());
            if (response == null) throw new Error("Server unresponsive");
            if (response.contains("ERR")) throw new Error("Failed to put into file, but server responsive");
        }
        return response.contains("OK");

    }

    static final List<String> priorityList = List.of("TODAY", "END", "BEGIN", "ONGOING");
    static int getPriority(String string){
        for (int i = 0 ; i < priorityList.size(); i++) {
            if (string.startsWith(priorityList.get(i))) {
                return i;
            }
        }
        return priorityList.size();
    }

    private void printYear(String request) {
        String[] words = request.split(" ");
        if (words.length < 2) return;
        int year = Integer.parseInt(words[1]);
        LocalDate starts = LocalDate.of(year, 1, 1);
        LocalDate ends = starts.plusYears(1);
        if (ends.isAfter(LocalDate.now().plusYears(4))) throw new InvalidRequestException("Too far ahead");
        int skippingCount = 0;
        int checkSkippingCount = 0;
        for (LocalDate d = starts; d.isBefore(ends); d = d.plusDays(1)){
            StringBuilder getBuilder = new StringBuilder()
                    .append("GET ")
                    .append(d)
                    .append("\n");
            String response = sendAndAwait(getBuilder.toString());
            if (response == null) throw new Error("Server unresponsive");
            if (!response.startsWith("VALUE: ")) {
                if (skippingCount == 0) {
                    System.out.println("...");
                }
                skippingCount++;
                continue;
            }
            skippingCount = 0;
            String responseValue = response.substring("VALUE: ".length());
            boolean first = true;
            String[] eventsSplit = responseValue.split(";");
            ArrayList<String> events = new ArrayList<>(Arrays.asList(eventsSplit));
            events.sort(Comparator.comparingInt(NetKit::getPriority));
            ArrayList<String> check = new ArrayList<>(Arrays.asList(eventsSplit));
            check.removeIf(s -> s.startsWith("ONGOING")||s.isBlank());

            if (check.isEmpty()) {
                if (checkSkippingCount == 0) {
                    System.out.println("... ");
                    checkSkippingCount++;
                }
                continue;
            }

            for (String s: events) {
                checkSkippingCount = 0;
                if (s.isBlank()) continue;
                if (first) {
                    System.out.print( Colours.date + d + Colours.RESET + " > ");
                    first = false;
                } else {
                    for (int i = 0; i < d.toString().length(); i++) {
                        System.out.print(" ");
                    }
                    System.out.print(" > ");
                }
                String[] split = s.split(":");
                if (s.contains("BEGIN")) {
                    split[0] = Colours.beginTag + split[0] + Colours.RESET;
                } else if (s.contains("END")) {
                    split[0] = Colours.endTag + split[0] + Colours.RESET;
                } else if (s.contains("ONGOING")){
                    split[0] = Colours.ongoingTag + split[0] + Colours.RESET;
                } else if (s.contains("TODAY")) {
                    split[0] = Colours.todayTag + split[0] + Colours.RESET;
                }
                split[1] = Colours.name + split[1] + Colours.RESET;
                System.out.print( split[0] + ":" + split[1] + "\n");
            }
        }
    }

    private void printName(String request) throws InvalidRequestException{
        String name = request.substring("PRINT ".length());
        String value = eventNameSearch(name);
        if (value == null) throw new InvalidRequestException("Name not found");
        value = value.substring("VALUE: ".length());
        String[] dates = value.split(";");

        if (value.contains("x")) {
            System.out.println("EVENT " +
                                Colours.name + name + Colours.RESET +
                                " --> " +
                                Colours.date + dates[0] + Colours.RESET);
        } else {
            System.out.println("PHASE " +
                                Colours.name + name + Colours.RESET +
                                " --> " +
                                Colours.date + dates[0] + Colours.RESET +
                                " to " +
                                Colours.date + dates[0] + Colours.RESET);

        }
    }

    public void sendClientRequest(String request) {
        boolean success;
        if (request.startsWith("CREATE PHASE ")) {
            try {

                success = createPhase(request);
                if (!success) {
                    System.out.println("Phase creation failed unexpectedly!");
                    deletePhase(request.replace("CREATE", "DELETE")); //this is not really bulletproof (format changes possible)
                } else {System.out.println("Phase successfully created!");}

            } catch (InvalidRequestException e) {
                System.out.println(e.getMessage());
            }

        } else if (request.startsWith("CREATE EVENT ")) {
            try {

                success = createEvent(request);
                if (!success) {
                    System.out.println("Event creation failed unexpectedly");
                    deleteEvent(request.replace("CREATE", "DELETE")); //this is not really bulletproof (format changes possible)
                } else { System.out.println("Event successfully created!"); }


            } catch (InvalidRequestException e) {
                System.out.println(e.getMessage());
            }

        } else if (request.startsWith("DELETE PHASE ")) {

            try {
                success = deletePhase(request);
                if (!success) System.out.println("Deleting phase failed unexpectedly");
                else {System.out.println("Event successfully deleted!");}

            } catch (InvalidRequestException e) {
                System.out.println(e.getMessage());
            }

        } else if (request.startsWith("DELETE EVENT ")) {
            try {
                success = deleteEvent(request);
                if (!success) System.out.println("Deleting event failed unexpectedly");
                else System.out.println("Event successfully deleted!");
            } catch (InvalidRequestException e) {
                System.out.println(e.getMessage());
            }
        } else if (request.startsWith("PRINT -y ")) {
            try {
                request = request.replace("-y ", "");
                printYear(request);
            } catch (InvalidRequestException e) {
                System.out.println(e.getMessage());
            }

        }else if (request.startsWith("PRINT -n ")) {
            try {
                request = request.replace("-n ", "");
                printName(request);
            } catch (InvalidRequestException e) {
                System.out.println(e.getMessage());
            }

        } else {
            System.out.println("This command does not exist!");
        }
    }
}
