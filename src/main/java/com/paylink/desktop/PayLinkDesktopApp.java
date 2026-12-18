package com.paylink.desktop;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.util.EnumMap;
import java.util.Map;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.NodeOrientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/** JavaFX desktop preview for the station-blue PayLink customer flow. */
public class PayLinkDesktopApp extends Application {

	private static final DecimalFormat EGP_FORMAT = new DecimalFormat("#,##0.00");
	private final PaymentWorkflow workflow = new PaymentWorkflow(new BigDecimal("2450.00"));
	private final BalanceVisibility balanceVisibility = new BalanceVisibility();
	private final Map<PaymentWorkflow.Service, Button> serviceButtons =
			new EnumMap<>(PaymentWorkflow.Service.class);
	private Label balanceValue;
	private Label feedback;
	private Label quoteValue;
	private Label serviceValue;
	private Label accountValue;
	private Button payButton;
	private PaymentWorkflow.Quote displayedQuote;

	@Override
	public void start(Stage stage) {
		BorderPane root = new BorderPane();
		root.getStyleClass().add("app-root");
		root.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
		root.setRight(sidebar());
		root.setCenter(mainContent());
		Scene scene = new Scene(root, 1160, 760);
		scene.getStylesheets().add(getClass().getResource("/station-blue.css").toExternalForm());
		stage.setTitle("PayLink | محفظتك في مكان واحد");
		stage.setMinWidth(900);
		stage.setMinHeight(680);
		stage.setScene(scene);
		stage.show();
	}

	private VBox sidebar() {
		VBox side = new VBox(24);
		side.getStyleClass().add("sidebar");
		side.setPadding(new Insets(28, 22, 22, 22));
		side.setPrefWidth(230);
		Label brand = new Label("◈  PayLink");
		brand.getStyleClass().add("brand");
		Label caption = new Label("محفظتك اليومية");
		caption.getStyleClass().add("muted");
		VBox brandBlock = new VBox(3, brand, caption);
		Label section = new Label("▤   دفع الفواتير");
		section.getStyleClass().add("nav-button-active");
		VBox navigation = new VBox(8, section);
		Region spacer = new Region();
		VBox.setVgrow(spacer, Priority.ALWAYS);
		Label demo = new Label("نسخة معاينة ببيانات تجريبية\nلا يتم خصم أموال فعلية");
		demo.getStyleClass().add("demo-note");
		side.getChildren().addAll(brandBlock, navigation, spacer, demo);
		return side;
	}

	private VBox mainContent() {
		VBox content = new VBox(20);
		content.getStyleClass().add("content");
		content.setPadding(new Insets(28, 34, 28, 34));
		HBox topbar = new HBox(12);
		topbar.setAlignment(Pos.CENTER_LEFT);
		Label greeting = new Label("أهلاً يا محمد 👋");
		greeting.getStyleClass().add("muted");
		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);
		Label profile = new Label("م");
		profile.getStyleClass().add("avatar");
		topbar.getChildren().addAll(greeting, spacer, new Label("حساب العميل"), profile);
		Label title = new Label("محفظتك في مكان واحد");
		title.getStyleClass().add("page-title");
		content.getChildren().addAll(topbar, title, balanceCard(), paymentPanel(), recentPanel());
		return content;
	}

	private HBox balanceCard() {
		HBox card = new HBox(18);
		card.getStyleClass().add("balance-card");
		card.setPadding(new Insets(22, 26, 22, 26));
		card.setAlignment(Pos.CENTER_LEFT);
		VBox copy = new VBox(7);
		Label label = new Label("رصيد المحفظة");
		label.getStyleClass().add("balance-caption");
		balanceValue = new Label(format(workflow.balance()) + " ج.م");
		balanceValue.getStyleClass().add("balance-value");
		Label note = new Label("رصيدك جاهز لدفع الفواتير");
		note.getStyleClass().add("balance-caption");
		copy.getChildren().addAll(label, balanceValue, note);
		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);
		ToggleButton visibility = new ToggleButton("إخفاء الرصيد");
		visibility.getStyleClass().add("visibility-button");
		visibility.setOnAction(event -> {
			boolean isVisible = balanceVisibility.toggle();
			balanceValue.setText(balanceVisibility.present(format(workflow.balance()) + " ج.م"));
			visibility.setText(isVisible ? "إخفاء الرصيد" : "إظهار الرصيد");
		});
		card.getChildren().addAll(copy, spacer, visibility);
		return card;
	}

	private VBox paymentPanel() {
		VBox panel = new VBox(15);
		panel.getStyleClass().add("panel");
		panel.setPadding(new Insets(20));
		Label heading = new Label("ادفع فاتورتك");
		heading.getStyleClass().add("section-title");
		Label hint = new Label("اختار الخدمة واكتب رقم المشترك للاستعلام عن الفاتورة");
		hint.getStyleClass().add("muted");	
		HBox services = new HBox(10);
		for (PaymentWorkflow.Service service : PaymentWorkflow.Service.values()) {
			Button button = new Button(service.arabicName());
			button.getStyleClass().add("service-button");
			button.setMaxWidth(Double.MAX_VALUE);
			HBox.setHgrow(button, Priority.ALWAYS);
			button.setOnAction(event -> selectService(service));
			serviceButtons.put(service, button);
			services.getChildren().add(button);
		}
		Label inputLabel = new Label("رقم المشترك");
		TextField account = new TextField();
		account.setPromptText("مثال: 12345678");
		account.setId("account-number");
		Button lookup = new Button("استعلم عن الفاتورة");
		lookup.getStyleClass().add("primary-button");
		lookup.setOnAction(event -> lookupBill(account.getText()));
		HBox inputRow = new HBox(10, account, lookup);
		inputRow.setAlignment(Pos.CENTER_RIGHT);
		HBox.setHgrow(account, Priority.ALWAYS);
		VBox quoteCard = quoteCard();
		feedback = new Label("اختار الخدمة للبدء — بيانات المعاينة تجريبية");
		feedback.getStyleClass().add("feedback");
		payButton = new Button("تأكيد الدفع");
		payButton.getStyleClass().add("primary-button");
		payButton.setMaxWidth(Double.MAX_VALUE);
		payButton.setDisable(true);
		payButton.setOnAction(event -> confirmPayment());
		panel.getChildren().addAll(heading, hint, services, inputLabel, inputRow, quoteCard, feedback, payButton);
		return panel;
	}

	private VBox quoteCard() {
		VBox card = new VBox(7);
		card.getStyleClass().add("quote-card");
		serviceValue = new Label("الخدمة: —");
		accountValue = new Label("رقم المشترك: —");
		quoteValue = new Label("المبلغ: —");
		card.getChildren().addAll(serviceValue, accountValue, quoteValue);
		return card;
	}

	private VBox recentPanel() {
		VBox panel = new VBox(8);
		panel.getStyleClass().add("panel");
		panel.setPadding(new Insets(16, 20, 16, 20));
		Label title = new Label("آخر فاتورة");
		title.getStyleClass().add("section-title");
		Label detail = new Label("⚡  كهرباء شمال القاهرة     •••• ٤٨٢١");
		Label amount = new Label("٣٨٥٫٥٠ ج.م     ·     مستحقة");
		amount.getStyleClass().add("muted");
		panel.getChildren().addAll(title, detail, amount);
		return panel;
	}

	private void selectService(PaymentWorkflow.Service service) {
		workflow.selectService(service);
		displayedQuote = null;
		for (Map.Entry<PaymentWorkflow.Service, Button> entry : serviceButtons.entrySet()) {
			entry.getValue().getStyleClass().remove("service-button-selected");
			if (entry.getKey() == service) {
				entry.getValue().getStyleClass().add("service-button-selected");
			}
		}
		serviceValue.setText("الخدمة: " + service.arabicName());
		accountValue.setText("رقم المشترك: —");
		quoteValue.setText("المبلغ: —");
		payButton.setDisable(true);
		feedback.setText("تم اختيار خدمة " + service.arabicName());
	}

	private void lookupBill(String accountNumber) {
		try {
			displayedQuote = workflow.lookup(accountNumber == null ? "" : accountNumber.trim());
			serviceValue.setText("الخدمة: " + displayedQuote.service().arabicName());
			accountValue.setText("رقم المشترك: " + displayedQuote.accountNumber());
			quoteValue.setText("إجمالي تجريبي: " + format(displayedQuote.amount()) + " ج.م");
			payButton.setDisable(false);
			feedback.setText("تم الاستعلام بنجاح (بيانات تجريبية)");
		} catch (IllegalArgumentException | IllegalStateException exception) {
			displayedQuote = null;
			payButton.setDisable(true);
			feedback.setText(exception.getMessage());
		}
	}

	private void confirmPayment() {
		try {
			PaymentWorkflow.Receipt receipt = workflow.confirmPayment();
			balanceValue.setText(balanceVisibility.present(format(receipt.remainingBalance()) + " ج.م"));
			quoteValue.setText("مرجع تجريبي: " + receipt.reference());
			feedback.setText("تم تأكيد العملية التجريبية — لم يتم خصم أموال فعلية");
			payButton.setDisable(true);
			displayedQuote = null;
		} catch (IllegalStateException exception) {
			feedback.setText(exception.getMessage());
		}
	}

	private String format(BigDecimal amount) {
		return EGP_FORMAT.format(amount);
	}

	public static void main(String[] args) {
		launch(args);
	}
}
