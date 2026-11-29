.class public final Lberr/aosios/fact/nav/TikTokFloatingBar$ButtonClick;
.super Ljava/lang/Object;


# interfaces
.implements Landroid/view/View$OnClickListener;


# instance fields
.field private final activity:Landroid/app/Activity;

.field private final label:Ljava/lang/String;


# direct methods
.method public constructor <init>(Landroid/app/Activity;Ljava/lang/String;)V
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    iput-object p1, p0, Lberr/aosios/fact/nav/TikTokFloatingBar$ButtonClick;->activity:Landroid/app/Activity;

    iput-object p2, p0, Lberr/aosios/fact/nav/TikTokFloatingBar$ButtonClick;->label:Ljava/lang/String;

    return-void
.end method


# virtual methods
.method public onClick(Landroid/view/View;)V
    .locals 2

    iget-object v0, p0, Lberr/aosios/fact/nav/TikTokFloatingBar$ButtonClick;->activity:Landroid/app/Activity;

    iget-object v1, p0, Lberr/aosios/fact/nav/TikTokFloatingBar$ButtonClick;->label:Ljava/lang/String;

    invoke-static {v0, v1}, Lberr/aosios/fact/nav/TikTokFloatingBar;->navigate(Landroid/app/Activity;Ljava/lang/String;)V

    return-void
.end method
