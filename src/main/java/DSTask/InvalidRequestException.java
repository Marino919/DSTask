package DSTask;

public class InvalidRequestException extends IllegalArgumentException{
    public InvalidRequestException() {
        super("User input contains forbidden characters or values");
    }
    public InvalidRequestException(String message) {
        super(message);
    }
}
