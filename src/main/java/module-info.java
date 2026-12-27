module com.example.tournament_master 
{
   requires javafx.controls;
   requires javafx.fxml;
   requires javafx.graphics;
   requires java.desktop;
   opens app to javafx.fxml, javafx.graphics;
   opens ui.main to javafx.fxml;
   opens ui.bracket to javafx.fxml;
}
